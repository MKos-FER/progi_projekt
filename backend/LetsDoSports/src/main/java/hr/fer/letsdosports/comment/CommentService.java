package hr.fer.letsdosports.comment;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
public class CommentService{

    private final CommentRepository comments;
    private final JdbcClient jdbc;

    public CommentService(CommentRepository comments, JdbcClient jdbc){
        this.comments=comments;
        this.jdbc=jdbc;
    }

}