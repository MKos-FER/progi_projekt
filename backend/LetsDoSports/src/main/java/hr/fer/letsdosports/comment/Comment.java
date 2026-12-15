package hr.fer.letsdosports.comment;

import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter
public class Comment{
    private Long id;
    private Long eventId;
    private Long senderId;
    private Long replyToId;
    private String content;
    private LocalDate sentAt;
    private LocalDate editedAt;
    private LocalDate deletedAt;
}