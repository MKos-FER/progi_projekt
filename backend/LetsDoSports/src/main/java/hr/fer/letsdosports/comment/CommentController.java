package hr.fer.letsdosports.comment;

import hr.fer.letsdosports.auth.CurrentUserId;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/events")
public class CommentController {

    private final CommentService service;
    public CommentController(CommentService service){this.service=service;}

    @GetMapping("/{eventId}/comments")
    public List<CommentResponse> getComments(@PathVariable Long eventId){
        return service.getComments(eventId);
    }

    @PostMapping("/{eventId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public CommentResponse postComment(@CurrentUserId Long userId, @PathVariable Long eventId, @Valid @RequestBody CreateCommentRequest comment){
        return service.createComment(userId, eventId, comment);
    }

    @PatchMapping("/{eventId}/comments/{commentId}")
    public CommentResponse editComment(@CurrentUserId Long userId, @PathVariable Long eventId, @PathVariable Long commentId, @Valid @RequestBody UpdateCommentRequest comment){
        return service.update(userId, commentId, eventId, comment);
    }

    @DeleteMapping("/{eventId}/comments/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteComment(@CurrentUserId Long userId, @PathVariable Long eventId, @PathVariable Long commentId){
        service.delete(userId, eventId, commentId);
    }
}