package hr.fer.letsdosports.comment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CreateCommentRequest(
    @NotBlank String text,
    Long replyToCommentId
) {}
