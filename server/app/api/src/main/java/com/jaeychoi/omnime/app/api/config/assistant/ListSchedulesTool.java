package com.jaeychoi.omnime.app.api.config.assistant;

import java.time.ZoneId;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.jaeychoi.omnime.domain.assistant.tool.AgentTool;
import com.jaeychoi.omnime.domain.assistant.tool.ToolContext;
import com.jaeychoi.omnime.domain.assistant.tool.ToolEntity;
import com.jaeychoi.omnime.domain.assistant.tool.ToolInput;
import com.jaeychoi.omnime.domain.assistant.tool.ToolOutput;
import com.jaeychoi.omnime.domain.assistant.tool.ToolParam;
import com.jaeychoi.omnime.domain.assistant.tool.ToolSpec;
import com.jaeychoi.omnime.domain.interpretation.ai.UserTimezoneResolver;
import com.jaeychoi.omnime.domain.schedule.model.Schedule;
import com.jaeychoi.omnime.domain.schedule.occurrence.ScheduleOccurrence;
import com.jaeychoi.omnime.domain.schedule.sharing.HiddenFields;
import com.jaeychoi.omnime.domain.schedule.sharing.ScheduleMembers;
import com.jaeychoi.omnime.domain.schedule.sharing.SharingBadge;
import com.jaeychoi.omnime.domain.schedule.sharing.ViewSchedule;
import com.jaeychoi.omnime.domain.schedule.usecase.ListScheduleOccurrences;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public final class ListSchedulesTool implements AgentTool {
    static final int MAX_ITEMS = 80;

    private static final ToolSpec SPEC = new ToolSpec(
            "list_schedules",
            "List-schedules tool prompt",
            List.of(
                    ToolParam.text("from", "Start-date param prompt"),
                    ToolParam.text("to", "End-date param prompt"),
                    ToolParam.optionalText("query", "Query param prompt")),
            "일정 보는 중");

    private final ListScheduleOccurrences occurrences;
    private final ViewSchedule viewSchedule;
    private final UserTimezoneResolver timezones;
    private final ScheduleMembers members;

    @Override
    public ToolSpec spec() {
        return SPEC;
    }

    @Override
    public ToolOutput execute(ToolInput input, ToolContext context) {
        UUID userId = context.principal().userId();
        ZoneId zone = timezones.timezoneOf(userId);
        DayRange range = DayRange.of(input.requireText("from"), input.requireText("to"), zone);
        List<ScheduleOccurrence> found = occurrences.list(userId, range.startAt(), range.endAt(), zone);
        Map<UUID, HiddenFields> hidden = hiddenOf(
                userId, found.stream().map(ScheduleOccurrence::schedule).toList());
        String query = input.text("query")
                .map(text -> text.toLowerCase(Locale.ROOT).strip())
                .orElse("");

        List<ScheduleOccurrence> shown = found.stream()
                .map(occurrence -> hidden.getOrDefault(occurrence.schedule().id(), HiddenFields.none())
                        .applyTo(occurrence))
                .toList();
        List<ScheduleOccurrence> matched =
                shown.stream().filter(occurrence -> matches(occurrence, query)).toList();

        boolean noTitleMatch = !query.isEmpty() && matched.isEmpty() && !shown.isEmpty();
        List<ToolEntity> entities = (noTitleMatch ? shown : matched)
                .stream()
                        .limit(MAX_ITEMS)
                        .map(occurrence -> ScheduleFields.of(occurrence, zone))
                        .toList();
        Map<UUID, String> kinds = members.ownerCategoryTypesOf(
                entities.stream().map(ToolEntity::id).distinct().toList());
        entities = entities.stream()
                .map(entity -> ScheduleFields.withKinds(entity, kinds))
                .toList();
        Map<String, Object> notes = new LinkedHashMap<>();
        notes.put("count", entities.size());
        if (noTitleMatch) {
            context.taint().markGuessed();
            notes.put(
                    "no_title_match",
                    "No-title-match guidance prompt");
        }
        if (entities.isEmpty()) {
            notes.put("hint", "Empty-range hint prompt");
        }
        return ScheduleFields.othersTextIfAny(new ToolOutput(entities, notes), members, userId);
    }

    private Map<UUID, HiddenFields> hiddenOf(UUID userId, Collection<Schedule> schedules) {
        Map<UUID, Schedule> unique = new LinkedHashMap<>();
        schedules.forEach(schedule -> unique.putIfAbsent(schedule.id(), schedule));
        Map<UUID, HiddenFields> hidden = new LinkedHashMap<>();
        for (Map.Entry<UUID, SharingBadge> badge :
                viewSchedule.badgesOf(userId, unique.values()).entrySet()) {
            hidden.put(badge.getKey(), badge.getValue().hidden());
        }
        return hidden;
    }

    private static boolean matches(ScheduleOccurrence occurrence, String query) {
        if (query.isEmpty()) {
            return true;
        }
        String haystack =
                (nullToEmpty(occurrence.title()) + " " + nullToEmpty(occurrence.location())).toLowerCase(Locale.ROOT);
        for (String word : query.split("Whitespace pattern")) {
            if (!haystack.contains(word)) {
                return false;
            }
        }
        return true;
    }

    private static String nullToEmpty(String text) {
        return text == null ? "" : text;
    }
}
