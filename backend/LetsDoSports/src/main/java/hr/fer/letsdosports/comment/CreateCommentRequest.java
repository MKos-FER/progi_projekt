package hr.fer.letsdosports.comment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

public record CreateCommentRequest(
    @NotBlank String text,
    Long replyToCommentId
) {}
