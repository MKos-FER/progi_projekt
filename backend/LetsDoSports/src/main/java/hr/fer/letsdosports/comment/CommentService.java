package hr.fer.letsdosports.comment;

import hr.fer.letsdosports.auth.CurrentUserId;
import hr.fer.letsdosports.event.ApiValidationException;
import jakarta.validation.constraints.Null;
import org.apache.coyote.Response;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class CommentService{

    private final CommentRepository comments;
    private final JdbcClient jdbc;

    public CommentService(CommentRepository comments, JdbcClient jdbc){
        this.comments=comments;
        this.jdbc=jdbc;
    }

    private boolean exists(String sql, Object... params) {
        return jdbc.sql(sql).params(List.of(params)).query(Boolean.class).single();
    }

    private void validateComment(Long eventId, Long replyToId){
        Map<String, String> errors= new LinkedHashMap<>();

        boolean eventIdOk=exists(
                "SELECT EXISTS(SELECT 1 FROM events WHERE id = ?)",
                eventId
        );
        if(!eventIdOk){
            errors.put("eventId: "+ eventId , "Događanje " + eventId + " ne postoji");
        }

        if (replyToId!=null){
            boolean replyToIdOk = exists(
            "SELECT EXISTS(SELECT 1 FROM messages WHERE id = ? AND event_id = ?)",
                replyToId, eventId
            );
            if (!replyToIdOk){
                errors.put("replyToId: "+replyToId, "Originalni komentar "+ replyToId + "ne postoji.");
            }
        }

        if (!errors.isEmpty()) throw new ApiValidationException(errors);
    }

    public void lockComment(Long commentId){
        boolean foundComment = jdbc.sql("SELECT id FROM messages WHERE id = :id FOR UPDATE ").param("id", commentId).query(Long.class).optional().isPresent();
        if (!foundComment){
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Komentar "+commentId+" ne postoji.");
        }
    }

    @Transactional
    public CommentResponse createComment(Long userId, Long eventId, CreateCommentRequest req){
        validateComment(eventId, req.replyToCommentId());
        boolean foundParticipant = jdbc.sql("""
                SELECT EXISTS(SELECT 1 FROM event_members WHERE event_id = :eventId AND user_id = :userId)
                """).param("eventId", eventId).param("userId", userId).query(Boolean.class).single();
        if (!foundParticipant){
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Korisnik "+ userId+ " nije član događanja "+ eventId+".");
        }


        Comment comment= new Comment();
        comment.setSenderId(userId);
        comment.setEventId(eventId);
        comment.setReplyToId(req.replyToCommentId());
        comment.setContent(req.text());
        comment.setSentAt(OffsetDateTime.now());
        comment.setEditedAt(null);
        comment.setDeletedAt(null);

        Long commentId=comments.createComment(comment);
        return comments.getResponseById(commentId).orElseThrow();

    }

    @Transactional
    public CommentResponse update(Long userId, Long commentId, Long eventId, UpdateCommentRequest comment){
        lockComment(commentId);
        validateComment(eventId, null);
        Comment c = comments.getById(commentId)
        .filter(x -> x.getEventId().equals(eventId))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Komentar ne postoji."));
        if (c.getDeletedAt() != null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Komentar je obrisan.");
        if (!c.getSenderId().equals(userId)) {
            throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Nemate pravo obrisati ovaj komentar."
            );
        }
        c.setContent(comment.text());
        c.setEditedAt(OffsetDateTime.now());

        comments.updateComment(c);
        return comments.getResponseById(commentId).orElseThrow();
    }

    @Transactional
    public void delete(Long userId, Long eventId, Long commentId){
        lockComment(commentId);
        Comment c = comments.getById(commentId)
        .filter(x -> x.getEventId().equals(eventId))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Komentar ne postoji."));
        if (!c.getSenderId().equals(userId)) {
            throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Nemate pravo obrisati ovaj komentar."
            );
        }

        if (c.getDeletedAt() != null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Komentar je već obrisan."
            );
        }

        c.setDeletedAt(OffsetDateTime.now());

        comments.updateComment(c);
    }

    public List<CommentResponse> getComments(Long eventId){
        boolean eventIdOk=exists(
                "SELECT EXISTS(SELECT 1 FROM events WHERE id = ?)",
                eventId
        );
        if(!eventIdOk){
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Događanje " + eventId + " ne postoji"
            );
        }
        return comments.getEventComments(eventId);
    }

}