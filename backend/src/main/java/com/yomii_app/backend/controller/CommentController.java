package com.yomii_app.backend.controller;

import com.yomii_app.backend.dto.request.CommentCreationRequest;
import com.yomii_app.backend.dto.request.CommentUpdateRequest;
import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.service.CommentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/comment")
public class CommentController {
    @Autowired
    private CommentService commentService;

    @PostMapping
    Comment createComment(@RequestBody CommentCreationRequest request){
        return commentService.createComment(request);
    }

    @GetMapping
    List<Comment> getComments(){
        return commentService.getComments();
    }

    @GetMapping("/{commentId}")
    Comment getComment(@PathVariable("commentId") Long commentId){
        return commentService.getComment(commentId);
    }

    @PutMapping("/{commentId}")
    Comment updateComment(@PathVariable Long commentId, @RequestBody CommentUpdateRequest request){
        return commentService.updateComment(commentId,request);
    }

    @DeleteMapping("/{commentId}")
    String deleteComment(@PathVariable Long commentId){
        commentService.deleteComment(commentId);
        return "Comment has been deleted";
    }
}
