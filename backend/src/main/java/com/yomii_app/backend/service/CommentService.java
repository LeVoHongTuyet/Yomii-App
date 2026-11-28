package com.yomii_app.backend.service;

import com.yomii_app.backend.dto.request.CommentCreationRequest;
import com.yomii_app.backend.dto.request.CommentUpdateRequest;
import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.repository.CommentRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CommentService {
    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private UserService userService;

    @Autowired
    private StoryService storyService;

    public Comment createComment(CommentCreationRequest request){
        Comment comment = new Comment();

        comment.setUser(userService.getUser(request.getUserId()));
        comment.setStory(storyService.getStory(request.getStoryId()));
        comment.setContent(request.getContent());
        comment.setStatus(request.getStatus());

        return commentRepository.save(comment);
    }

    public List<Comment> getComments(){
        return commentRepository.findAll();
    }

    public Comment getComment(Long id){
        return commentRepository.findById(id).orElseThrow(()->new RuntimeException("Comment not found"));
    }

    public Comment updateComment(Long commentId, CommentUpdateRequest request){
        Comment comment = getComment(commentId);

        comment.setUser(userService.getUser(request.getUserId()));
        comment.setStory(storyService.getStory(request.getStoryId()));
        comment.setContent(request.getContent());
        comment.setStatus(request.getStatus());

        return commentRepository.save(comment);
    }

    public void deleteComment(Long commentId){
        commentRepository.deleteById(commentId);
    }
}
