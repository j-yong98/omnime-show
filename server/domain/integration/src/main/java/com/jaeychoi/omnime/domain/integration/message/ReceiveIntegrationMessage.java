package com.jaeychoi.omnime.domain.integration.message;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.jaeychoi.omnime.domain.integration.connection.IntegrationConnection;
import com.jaeychoi.omnime.domain.integration.connection.IntegrationConnectionRepository;
import com.jaeychoi.omnime.domain.integration.connection.IntegrationConnectionStatus;
import com.jaeychoi.omnime.domain.integration.connection.IntegrationNeedsReconsentException;
import com.jaeychoi.omnime.domain.integration.connection.RefreshIntegrationConnection;
import com.jaeychoi.omnime.domain.integration.provider.IntegrationProviderNotFoundException;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class ReceiveIntegrationMessage {
    private final Map<String, InboundEventGateway> gateways;
    private final IntegrationConnectionRepository connections;
    private final RefreshIntegrationConnection refresh;
    private final SeenMessageMemory seen;
    private final MessageScreeningGateway screening;
    private final Clock clock;

    public ReceiveIntegrationMessage(
            List<InboundEventGateway> gateways,
            IntegrationConnectionRepository connections,
            RefreshIntegrationConnection refresh,
            SeenMessageMemory seen,
            MessageScreeningGateway screening,
            Clock clock) {
        Map<String, InboundEventGateway> byProviderKey = new LinkedHashMap<>();
        gateways.forEach(gateway -> byProviderKey.put(gateway.providerKey(), gateway));
        this.gateways = Map.copyOf(byProviderKey);
        this.connections = connections;
        this.refresh = refresh;
        this.seen = seen;
        this.screening = screening;
        this.clock = clock;
    }

    public InboundEventOutcome receive(RawInboundEvent event) {
        InboundEventGateway gateway = gatewayFor(event.providerKey());

        gateway.verify(event);

        return gateway.handshake(event).map(InboundEventOutcome::handshake).orElseGet(() -> handOff(gateway, event));
    }

    private InboundEventOutcome handOff(InboundEventGateway gateway, RawInboundEvent event) {
        int queued = 0;
        int duplicates = 0;
        int ignored = 0;
        for (InboundMessageRef ref : gateway.parse(event)) {
            RoomMessageKey key = RoomMessageKey.of(gateway.providerKey(), ref);
            if (!firstSighting(key)) {
                duplicates++;
            } else if (receiveOnce(gateway, key, ref)) {
                queued++;
            } else {
                ignored++;
            }
        }
        return InboundEventOutcome.received(queued, duplicates, ignored);
    }

    private boolean firstSighting(RoomMessageKey key) {
        try {
            return seen.rememberFirstSighting(key);
        } catch (RuntimeException unavailable) {
            log.warn("seen-message memory did not answer, receiving the message anyway: {}", unavailable.toString());
            return true;
        }
    }

    private boolean receiveOnce(InboundEventGateway gateway, RoomMessageKey key, InboundMessageRef ref) {
        List<IntegrationConnection> subscribers = subscribersOf(gateway, ref);
        if (subscribers.isEmpty()) {
            return false;
        }
        boolean queued = false;
        try {
            queued = fetchOnce(gateway, ref, subscribers)
                    .map(this::handOffForScreening)
                    .orElse(false);
            return queued;
        } finally {
            if (!queued) {
                forget(key);
            }
        }
    }

    private List<IntegrationConnection> subscribersOf(InboundEventGateway gateway, InboundMessageRef ref) {
        Instant now = clock.instant();
        return connections.findAllSelectingRoom(gateway.providerKey(), ref.externalRoomId()).stream()
                .filter(connection -> connection.statusAt(now) == IntegrationConnectionStatus.CONNECTED)
                .filter(connection -> gateway.reaches(ref, connection))
                .sorted(Comparator.comparing((IntegrationConnection connection) ->
                        !connection.externalAccountId().equals(ref.externalAccountId())))
                .toList();
    }

    private Optional<ScreeningCandidate> fetchOnce(
            InboundEventGateway gateway, InboundMessageRef ref, List<IntegrationConnection> subscribers) {
        List<IntegrationConnection> recipients = new ArrayList<>(subscribers);
        for (IntegrationConnection subscriber : subscribers) {
            IntegrationConnection fresh;
            try {
                fresh = refresh.ensureFreshAccessToken(subscriber);
            } catch (IntegrationNeedsReconsentException needsReconsent) {
                recipients.remove(subscriber);
                continue;
            }
            try {
                InboundMessage message = gateway.materialize(fresh, ref);
                return Optional.of(ScreeningCandidate.ofRoom(
                        gateway.providerKey(),
                        fresh.id(),
                        recipients.stream().map(IntegrationConnection::id).toList(),
                        message,
                        clock.instant()));
            } catch (InboundMessageDeniedException denied) {
                log.info(
                        "{} message body was denied to connection {}, trying the next subscriber",
                        gateway.providerKey(),
                        fresh.id());
                recipients.remove(subscriber);
            } catch (InboundMessageUnavailableException unavailable) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    private boolean handOffForScreening(ScreeningCandidate candidate) {
        try {
            screening.submit(candidate);
            log.info(
                    "message queued once for {} recipients, body fetched by connection {}",
                    candidate.recipientConnectionIds().size(),
                    candidate.fetchedByConnectionId());
            return true;
        } catch (RuntimeException notQueued) {
            log.warn("message was dropped, screening queue did not take it: {}", notQueued.toString());
            return false;
        }
    }

    private void forget(RoomMessageKey key) {
        try {
            seen.forget(key);
        } catch (RuntimeException unavailable) {
            log.warn("seen-message memory could not forget a message: {}", unavailable.toString());
        }
    }

    private InboundEventGateway gatewayFor(String providerKey) {
        InboundEventGateway gateway = gateways.get(providerKey);
        if (gateway == null) {
            throw new IntegrationProviderNotFoundException(providerKey);
        }
        return gateway;
    }
}
