package com.jaeychoi.omnime.app.api.worker;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import jakarta.annotation.PostConstruct;

import org.springframework.stereotype.Component;

import com.jaeychoi.omnime.app.api.config.QuotedTitle;
import com.jaeychoi.omnime.domain.assistant.action.PendingAction;
import com.jaeychoi.omnime.domain.assistant.action.PendingActionStore;
import com.jaeychoi.omnime.domain.integration.provider.IntegrationProviderRepository;
import com.jaeychoi.omnime.domain.interpretation.ai.InterpretationSource;
import com.jaeychoi.omnime.domain.interpretation.job.InterpretationEvent;
import com.jaeychoi.omnime.domain.interpretation.job.InterpretationEventSubscriber;
import com.jaeychoi.omnime.domain.interpretation.job.InterpretationEventType;
import com.jaeychoi.omnime.domain.interpretation.job.InterpretationJob;
import com.jaeychoi.omnime.domain.interpretation.job.InterpretationJobRepository;
import com.jaeychoi.omnime.domain.interpretation.job.InterpretationJobStatus;
import com.jaeychoi.omnime.domain.interpretation.job.InterpretationPurpose;
import com.jaeychoi.omnime.domain.interpretation.job.JobAnswers;
import com.jaeychoi.omnime.domain.interpretation.job.ListRequestProposals;
import com.jaeychoi.omnime.domain.interpretation.proposal.ProposalStatus;
import com.jaeychoi.omnime.domain.interpretation.proposal.ProposalType;
import com.jaeychoi.omnime.domain.interpretation.proposal.ScheduleProposal;
import com.jaeychoi.omnime.domain.interpretation.proposal.ScheduleProposalRepository;
import com.jaeychoi.omnime.domain.interpretation.view.CalendarViewRepository;
import com.jaeychoi.omnime.domain.notification.NotificationCategory;
import com.jaeychoi.omnime.domain.notification.NotificationKey;
import com.jaeychoi.omnime.domain.notification.PushNotification;
import com.jaeychoi.omnime.domain.notification.SendPushNotification;
import com.jaeychoi.omnime.domain.schedule.team.TeamCard;
import com.jaeychoi.omnime.domain.schedule.team.TeamDirectory;
import com.jaeychoi.omnime.domain.schedule.team.TeamLifecycle;
import com.jaeychoi.omnime.domain.schedule.team.TeamMembership;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class InterpretationResultPushNotifier {
    private static final String ANSWERED_TITLE = "Omni가 답했어요";

    private static final int ANSWER_PREVIEW_LENGTH = 60;

    private final InterpretationEventSubscriber events;
    private final InterpretationJobRepository jobs;
    private final SendPushNotification sendPush;

    private final CalendarViewRepository views;

    private final ListRequestProposals requestProposals;

    private final ScheduleProposalRepository proposals;

    private final TeamDirectory teams;

    private final IntegrationProviderRepository providers;

    private final JobAnswers answers;

    private final PendingActionStore actions;

    @PostConstruct
    void start() {
        events.subscribe(this::notifyOf);
    }

    void notifyOf(InterpretationEvent event) {
        if (event.type() != InterpretationEventType.INTERPRETATION_COMPLETED || event.jobId() == null) {
            return;
        }
        try {
            jobs.findById(event.jobId()).ifPresent(job -> send(job, event));
        } catch (RuntimeException unavailable) {
            log.warn("interpretation result push skipped: {}", unavailable.toString());
        }
    }

    private void send(InterpretationJob job, InterpretationEvent event) {
        if (job.roomOrigin() != null && job.roomOrigin().fromTeam()) {
            sendToTeam(job, job.roomOrigin().teamId());
            return;
        }
        if (!InterpretationSource.userSubmittedValues().contains(job.inputSource())) {
            return;
        }
        NotificationCategory category = NotificationCategory.REQUESTED_ANALYSIS;
        copyFor(job, category)
                .ifPresent(copy -> sendPush.send(
                        job.userId(),
                        category,
                        NotificationKey.interpretationResult(category, job.id()),
                        new PushNotification(copy.title(), copy.body(), payload(event))));
    }

    private void sendToTeam(InterpretationJob job, UUID teamId) {
        if (job.status() != InterpretationJobStatus.DONE || job.interpretationId() == null) {
            return;
        }
        List<ScheduleProposal> pending = proposals.findTeamGroupMembers(teamId, job.interpretationId()).stream()
                .filter(proposal -> proposal.status() == ProposalStatus.PENDING)
                .toList();
        if (pending.isEmpty() || teams.statusOf(teamId).orElse(null) != TeamLifecycle.ACTIVE) {
            return;
        }
        TeamCard team = teams.cardsOf(List.of(teamId)).get(teamId);
        if (team == null) {
            return;
        }
        PushNotification notification =
                new PushNotification(teamTitleOf(team), teamBodyOf(job, pending) + ".", teamPayload(teamId));
        NotificationKey key = NotificationKey.team(teamId, "proposal:" + job.id(), job.createdAt());
        for (TeamMembership member : teams.membersOf(teamId)) {
            try {
                sendPush.send(member.userId(), NotificationCategory.TEAM, key, notification);
            } catch (RuntimeException failed) {
                log.warn("team proposal push to a member skipped: {}", failed.toString());
            }
        }
    }

    private static String teamTitleOf(TeamCard team) {
        return team.name() == null || team.name().isBlank() ? "모임" : team.name();
    }

    private String teamBodyOf(InterpretationJob job, List<ScheduleProposal> pending) {
        ScheduleProposal first = pending.getFirst();
        String providerKey = first.team().providerKey() != null ? first.team().providerKey() : job.inputSource();
        String messenger = providers
                .findByKey(providerKey)
                .map(provider -> provider.displayName())
                .orElse(providerKey);
        String roomName = first.team().roomName();
        String where = roomName == null || roomName.isBlank()
                ? messenger + "에서"
                : messenger + "의 " + new QuotedTitle(roomName).quoted() + "에서";
        QuotedTitle title = new QuotedTitle(first.proposedSchedule().title());
        if (title.isBlank()) {
            return where + " 일정 " + pending.size() + "개를 찾았어요";
        }
        String what = pending.size() == 1 ? title.quoted() : title.quoted() + " 외 " + (pending.size() - 1) + "개";
        return where + " " + what + " 일정을 찾았어요";
    }

    private static Map<String, String> teamPayload(UUID teamId) {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("type", "team_proposal_found");
        data.put("teamId", teamId.toString());
        return data;
    }

    private Optional<Copy> copyFor(InterpretationJob job, NotificationCategory category) {
        if (job.purpose() == InterpretationPurpose.ANALYZE) {
            return analysisCopyFor(job);
        }

        if (job.status() == InterpretationJobStatus.DONE
                && job.interpretationId() == null
                && !views.answered(job.id())) {
            return answeredCopyFor(job);
        }
        return switch (job.status()) {
            case DONE -> Optional.of(
                    job.interpretationId() == null ? new Copy("분석이 끝났어요", "물어보신 일정을 찾아봤어요.") : proposedCopyFor(job));
            case NO_SCHEDULE -> Optional.of(new Copy("분석이 끝났어요", "보내신 내용에서 일정을 찾지 못했어요."));
            case FAILED -> Optional.of(new Copy("분석을 마치지 못했어요", "잠시 후 다시 시도해 주세요."));
            case PENDING, RUNNING, HELD, WAITING -> Optional.empty();
        };
    }

    private Optional<Copy> answeredCopyFor(InterpretationJob job) {
        List<UUID> request = List.of(job.id());
        long cards = actions.ofRequests(job.userId(), request).stream()
                .filter(action -> action.status() == PendingAction.Status.PENDING)
                .count();
        if (cards > 0) {
            return Optional.of(new Copy(
                    ANSWERED_TITLE,
                    cards == 1 ? "확인할 일이 있어요. 눌러서 확인해 주세요." : "확인할 일이 " + cards + "개 있어요. 눌러서 확인해 주세요."));
        }
        boolean closedCards = !proposals.findDismissedBy(job.userId(), request).isEmpty()
                || !actions.closedBy(job.userId(), request).isEmpty();
        if (closedCards) {
            return Optional.empty();
        }
        Optional<String> said =
                Optional.ofNullable(answers.answersOf(job.userId(), request).get(job.id()));
        if (said.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Copy(ANSWERED_TITLE, firstLineOf(said.get())));
    }

    static String firstLineOf(String answer) {
        String line = answer.strip().lines().findFirst().orElse("").strip();
        if (line.isEmpty()) {
            return "답을 확인해 주세요.";
        }
        if (line.codePointCount(0, line.length()) <= ANSWER_PREVIEW_LENGTH) {
            return line;
        }
        return line.substring(0, line.offsetByCodePoints(0, ANSWER_PREVIEW_LENGTH))
                        .stripTrailing() + "…";
    }

    private Copy proposedCopyFor(InterpretationJob job) {
        List<ScheduleProposal> proposals =
                requestProposals.byRequest(job.userId(), List.of(job)).getOrDefault(job.id(), List.of());
        List<ScheduleProposal> applied = proposals.stream()
                .filter(proposal -> proposal.status() == ProposalStatus.ACCEPTED)
                .toList();
        long pending = proposals.stream()
                .filter(proposal -> proposal.status() == ProposalStatus.PENDING)
                .count();
        if (applied.isEmpty()) {
            return new Copy("일정을 찾았어요", "확인하고 넣을 것을 골라 주세요.");
        }
        Applied done = Applied.of(applied);
        QuotedTitle title = applied.size() == 1
                ? new QuotedTitle(applied.getFirst().proposedSchedule().title())
                : new QuotedTitle(null);
        String what = title.isBlank() ? "일정 " + applied.size() + "개를" : title.withObjectParticle();
        if (pending > 0) {
            return new Copy(done.title, applied.size() + "개를 " + done.past + "고, " + pending + "개는 확인이 필요해요.");
        }
        if (done == Applied.MIXED) {
            return new Copy(done.title, applied.size() + "개를 반영했어요.");
        }
        return new Copy(done.title, what + (done == Applied.PUT ? " 캘린더에 " : " ") + done.past + "어요.");
    }

    private enum Applied {
        PUT("일정을 넣었어요", "넣었"),
        CHANGED("일정을 바꿨어요", "바꿨"),
        REMOVED("일정을 지웠어요", "지웠"),
        MIXED("일정을 반영했어요", "반영했");

        private final String title;
        private final String past;

        Applied(String title, String past) {
            this.title = title;
            this.past = past;
        }

        static Applied of(List<ScheduleProposal> applied) {
            Set<Applied> kinds =
                    applied.stream().map(proposal -> of(proposal.type())).collect(Collectors.toSet());
            return kinds.size() == 1 ? kinds.iterator().next() : MIXED;
        }

        private static Applied of(ProposalType type) {
            return switch (type) {
                case CREATE -> PUT;
                case UPDATE, ADD_STEPS, EDIT_STEPS, EDIT_COURSE -> CHANGED;
                case CANCEL -> REMOVED;

                case ANSWER_INVITE -> CHANGED;
            };
        }
    }

    private static Optional<Copy> analysisCopyFor(InterpretationJob job) {
        return switch (job.status()) {
            case DONE -> Optional.of(new Copy("분석이 끝났어요", "제안을 확인하고 반영할 것을 골라 주세요."));
            case NO_SCHEDULE -> Optional.of(new Copy("분석이 끝났어요", "이 일정에서 제안할 것을 찾지 못했어요."));
            case FAILED -> Optional.of(new Copy("분석을 마치지 못했어요", "잠시 후 다시 시도해 주세요."));
            case PENDING, RUNNING, HELD, WAITING -> Optional.empty();
        };
    }

    private static Map<String, String> payload(InterpretationEvent event) {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("type", event.type().wireName());
        data.put("jobId", event.jobId().toString());
        if (event.interpretationId() != null) {
            data.put("interpretationId", event.interpretationId().toString());
        }
        return data;
    }

    private record Copy(String title, String body) {}
}
