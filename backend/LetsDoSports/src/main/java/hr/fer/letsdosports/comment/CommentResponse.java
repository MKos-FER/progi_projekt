package hr.fer.letsdosports.comment;
import java.time.OffsetDateTime;

public record CommentResponse(
    Long commentId,
    Long eventId,
    Long senderId,
    Long replyToId,
    Long replySenderId,
    String replyContent,
    String content,
    OffsetDateTime sentAt,
    OffsetDateTime editedAt,
    OffsetDateTime deletedAt
) {}