package com.jaeychoi.omnime.app.api.config.assistant;

import java.util.Set;

import com.jaeychoi.omnime.domain.assistant.AgentDefinition;
import com.jaeychoi.omnime.domain.assistant.AgentLimits;

public final class AssistantAgents {
    private static final AgentLimits CARD_AGENT_LIMITS = new AgentLimits(5, 6, 12, 4000);

    public static final AgentDefinition SCHEDULE = new AgentDefinition(
            "schedule",
            "agent-schedule",
            Set.of(
                    "list_schedules",
                    "search_schedules",
                    "list_deleted_schedules",
                    "get_schedule",
                    "find_free_time",
                    "list_holidays",
                    "propose_creates",
                    "propose_update",
                    "propose_cancel",
                    "propose_steps",
                    "propose_revision",
                    "dismiss_card",
                    "list_memos",
                    "write_memo",
                    "propose_memo",
                    "propose_memo_done",
                    "list_sharing",
                    "propose_share",
                    "propose_course",
                    "propose_complete",
                    "propose_restore",
                    "propose_leave_schedule",
                    "edit_memo",
                    "get_edit_history",
                    "get_settings",
                    "propose_settings"),
            CARD_AGENT_LIMITS,
            true);

    public static final AgentDefinition TEAM = new AgentDefinition(
            "team",
            "agent-team",
            Set.of(
                    "list_teams",
                    "list_team_members",
                    "list_open_invites",
                    "list_schedules",
                    "search_schedules",
                    "find_free_time",
                    "list_holidays",
                    "list_join_requests",
                    "propose_team_event",
                    "propose_update",
                    "propose_cancel",
                    "propose_invite_answer",
                    "propose_time_poll",
                    "propose_create_team",
                    "propose_edit_team",
                    "propose_team_invite",
                    "propose_join_decision",
                    "propose_remove_member",
                    "propose_delete_team",
                    "list_time_polls",
                    "get_time_poll",
                    "propose_poll_answer",
                    "propose_poll_action",
                    "list_team_schedules",
                    "get_team_responses",
                    "propose_team_apply",
                    "propose_application_decision",
                    "set_team_schedule_hidden",
                    "propose_leave_team",
                    "propose_transfer_owner",
                    "propose_restore_team",
                    "propose_revision",
                    "dismiss_card"),
            CARD_AGENT_LIMITS,
            true);

    public static final AgentDefinition ANALYZE = new AgentDefinition(
            "analyze",
            "agent-analyze",
            Set.of(
                    "list_schedules",
                    "find_free_time",
                    "list_holidays",
                    "suggest_steps",
                    "suggest_new",
                    "suggest_edit",
                    "suggest_course"),
            new AgentLimits(5, 4, 8, 4000),
            true);

    public static final AgentDefinition MESSENGER = new AgentDefinition(
            "messenger",
            "agent-messenger",
            Set.of("list_schedules", "list_holidays", "propose_create"),
            new AgentLimits(4, 4, 6, 4000),
            false);

    public static final AgentDefinition GUIDE = new AgentDefinition(
            "guide",
            "agent-guide",
            Set.of(
                    "list_schedules",
                    "show_schedules",
                    "search_schedules",
                    "get_schedule",
                    "find_free_time",
                    "list_holidays",
                    "list_teams",
                    "list_team_members",
                    "list_open_invites",
                    "list_memos",
                    "get_edit_history",
                    "get_usage",
                    "list_held_requests",
                    "list_time_polls",
                    "get_time_poll",
                    "list_team_schedules",
                    "get_team_responses",
                    "get_settings",
                    "ask_schedule",
                    "ask_team"),
            new AgentLimits(6, 4, 10, 4000),
            true);

    public static final AgentDefinition GUIDE_READ_ONLY = new AgentDefinition(
            "guide_read_only",
            "agent-guide",
            Set.of(
                    "list_schedules",
                    "show_schedules",
                    "search_schedules",
                    "get_schedule",
                    "find_free_time",
                    "list_holidays",
                    "list_teams",
                    "list_team_members",
                    "list_open_invites",
                    "list_memos",
                    "get_edit_history",
                    "get_usage",
                    "list_held_requests",
                    "get_settings"),
            new AgentLimits(6, 4, 10, 4000),
            true);

    private AssistantAgents() {}
}
