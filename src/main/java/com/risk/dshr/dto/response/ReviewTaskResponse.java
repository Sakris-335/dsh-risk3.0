package com.risk.dshr.dto.response;

import com.risk.dshr.entity.ReviewTask;
import com.risk.dshr.entity.enums.ReviewTargetType;
import com.risk.dshr.entity.enums.ReviewTaskStatus;

import java.time.LocalDateTime;

public record ReviewTaskResponse(
        Long id,
        ReviewTargetType targetType,
        Long targetId,
        Long submitterId,
        String submitterUsername,
        ReviewTaskStatus status,
        String comment,
        Long reviewerId,
        String reviewerUsername,
        LocalDateTime reviewedAt,
        LocalDateTime createdAt
) {

    public static ReviewTaskResponse from(ReviewTask task) {
        return new ReviewTaskResponse(
                task.getId(),
                task.getTargetType(),
                task.getTargetId(),
                task.getSubmitter().getId(),
                task.getSubmitter().getUsername(),
                task.getStatus(),
                task.getComment(),
                task.getReviewer() == null
                        ? null : task.getReviewer().getId(),
                task.getReviewer() == null
                        ? null : task.getReviewer().getUsername(),
                task.getReviewedAt(),
                task.getCreatedAt()
        );
    }
}