package hr.fer.letsdosports.comment;
import org.springframework.cglib.core.Local;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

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
                rs.getObject("sent_at", LocalDate.class),
                rs.getObject("edited_at", LocalDate.class),
                rs.getObject("deleted_at", LocalDate.class)
        );
    }

    private static final String RESPONSE_SELECT = """
            SELECT c.id,
            c.event_id,
            c.sender_id,
            c.reply_to_id,
            r.sender_id as reply_sender_id,
            r.content as reply_content,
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

    public void createComment(Comment c){
        jdbc.sql("""
                INSERT INTO messages (event_id, sender_id, reply_to_id, content, sent_at, edited_at, deleted_at)
                VALUES (:eventId, :senderId, :replyToId, :content, :sentAt, :editedAt, :deletedAt)
                """)
                .param("event_id", c.getEventId())
                .param("sender_id", c.getSenderId())
                .param("reply_to_id", c.getReplyToId())
                .param("content", c.getContent())
                .param("sent_at", c.getSentAt())
                .param("edited_at", c.getEditedAt())
                .param("deleted_at", c.getDeletedAt());
    }

    public void updateComment(Long commentId, String newContent, LocalDate editedTime){
        jdbc.sql("""
                UPDATE messages
                SET content = :newContent,
                    edited_at = "editedTime
                WHERE id = :commentId
                """)
                .param("newContent", newContent)
                .param("editedTime", editedTime)
                .param("commentId", commentId);
    }


    public int deleteComment(Long eventId, Long commentId) {
    return jdbc.sql("""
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






}