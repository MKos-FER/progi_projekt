package hr.fer.letsdosports.comment;
import hr.fer.letsdosports.user.User;
import org.springframework.cglib.core.Local;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class CommentRepository {
    private final JdbcClient jdbc;
    private final JsonMapper mapper;

    public CommentRepository(JdbcClient jdbc, JsonMapper mapper){
        this.jdbc=jdbc;
        this.mapper=mapper;
    }

    private CommentResponse mapRow(ResultSet rs, int rowNum) throws SQLException{
        return new CommentResponse(
                rs.getLong("id"),
                rs.getLong("event_id"),
                rs.getLong("sender_id"),
                rs.getObject("reply_to_id", Long.class),
                rs.getObject("reply_sender_id", Long.class),
                rs.getString("reply_content"),
                rs.getString("content"),
                rs.getObject("sent_at", OffsetDateTime.class),
                rs.getObject("edited_at", OffsetDateTime.class),
                rs.getObject("deleted_at", OffsetDateTime.class)
        );
    }

    private static final String RESPONSE_SELECT = """
            SELECT c.id,
            c.event_id,
            c.sender_id,
            c.reply_to_id,
            r.sender_id as reply_sender_id,
            CASE WHEN r.deleted_at IS NULL THEN r.content END AS reply_content,
            c.content,
            c.sent_at,
            c.edited_at,
            c.deleted_at 
            FROM messages c
            LEFT JOIN messages as r ON c.reply_to_id=r.id
            WHERE 1=1
            """;

    public List<CommentResponse> getEventComments(Long eventId){
        return jdbc.sql(RESPONSE_SELECT + """
            AND c.event_id = :eventId
            AND c.deleted_at IS NULL
            ORDER BY c.sent_at ASC, c.id ASC
            """)
            .param("eventId", eventId)
            .query(this::mapRow)
            .list();
    }

    public Long createComment(Comment c){
        return jdbc.sql("""
                INSERT INTO messages (event_id, sender_id, reply_to_id, content, sent_at, edited_at, deleted_at)
                VALUES (:eventId, :senderId, :replyToId, :content, :sentAt, :editedAt, :deletedAt)
                RETURNING id
                """)
                .param("eventId", c.getEventId())
                .param("senderId", c.getSenderId())
                .param("replyToId", c.getReplyToId())
                .param("content", c.getContent())
                .param("sentAt", c.getSentAt())
                .param("editedAt", c.getEditedAt())
                .param("deletedAt", c.getDeletedAt())
                .query(Long.class)
                .single();
    }

    public void updateComment(Comment c){
        jdbc.sql("""
                UPDATE messages
                SET content = :newContent,
                    edited_at = :editedAt,
                    deleted_at = :deletedAt
                WHERE id = :commentId
                AND event_id = :eventId
                """)
                .param("newContent", c.getContent())
                .param("editedAt", c.getEditedAt())
                .param("deletedAt", c.getDeletedAt())
                .param("commentId", c.getId())
                .param("eventId", c.getEventId()).update();
    }


    public void deleteComment(Long eventId, Long commentId) {
        jdbc.sql("""
                        UPDATE messages
                        SET deleted_at = CURRENT_TIMESTAMP
                        WHERE id = :commentId
                        AND event_id = :eventId
                        AND deleted_at IS NULL
                        """)
                .param("eventId", eventId)
                .param("commentId", commentId)
                .update();
    }

    public Optional<Comment> getById(Long commentId){
        return jdbc.sql("""
                SELECT *
                FROM messages m
                WHERE m.id = :id
                """)
                .param("id", commentId)
                .query(Comment.class)
                .optional();
    }

    public Optional<CommentResponse> getResponseById(Long commentId){
        return jdbc.sql(RESPONSE_SELECT+"AND c.id = :commentId")
                .param("commentId", commentId)
                .query(this::mapRow)
                .optional();
    }





}