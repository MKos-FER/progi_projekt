package hr.fer.letsdosports.comment;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/events")
public class CommentController {

    private final CommentService service;
    public CommentController(CommentService service){this.service=service;}

    @GetMapping("/{eventId}/comments")
    public void getComments(@PathVariable Long eventId){

    }

    @PostMapping("/{eventId}/comments")
    public void postComments(@PathVariable Long eventId, @RequestBody Comment comment){

    }

    @DeleteMapping("/{eventId}/comments/{commentId}")
    public void deleteComment(@PathVariable Long eventId, @PathVariable Long commentId){

    }
}