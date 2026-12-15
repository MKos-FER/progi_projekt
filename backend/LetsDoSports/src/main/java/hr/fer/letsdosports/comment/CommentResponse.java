package hr.fer.letsdosports.comment;
import java.time.LocalDate;

public record CommentResponse(
    Long commentId,
    Long eventId,
    Long senderId,
    Long replyToId,
    Long replySenderId,
    String replyContent,
    String content,
    LocalDate sentAt,
    LocalDate editedAt,
    LocalDate deletedAt
) {}