package com.jaeychoi.omnime.domain.assistant;

import java.util.List;
import java.util.Optional;

import com.jaeychoi.omnime.domain.assistant.tool.RunTrail;

public interface AnswerCheck {
    Optional<String> correctionOf(String answer, List<RunTrail.Produced> madeThisRun);

    AnswerCheck NONE = (answer, madeThisRun) -> Optional.empty();
}
