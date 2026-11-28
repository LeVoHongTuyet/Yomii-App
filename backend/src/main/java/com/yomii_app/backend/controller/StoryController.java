package com.yomii_app.backend.controller;

import com.yomii_app.backend.dto.request.CategoryCreationRequest;
import com.yomii_app.backend.dto.request.CategoryUpdateRequest;
import com.yomii_app.backend.dto.request.StoryCreationRequest;
import com.yomii_app.backend.dto.request.StoryUpdateRequest;
import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.service.CategoryService;
import com.yomii_app.backend.service.StoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/story")
public class StoryController {
    @Autowired
    private StoryService storyService;

    @PostMapping
    Story createStory(@RequestBody StoryCreationRequest request){
    return storyService.createStory(request);
    }

    @GetMapping
    List<Story> getStories(){
        return storyService.getStories();
    }

    @GetMapping("/{storyId}")
    Story getStory(@PathVariable("storyId") Long storyId){
        return storyService.getStory(storyId);
    }


    @PutMapping("/{storyId}")
    Story updateStory(@PathVariable Long storyId, @RequestBody StoryUpdateRequest request){
        return storyService.updateStory(storyId,request);
    }


    @DeleteMapping("/{storyId}")
    String deleteStory(@PathVariable Long storyId){
        storyService.deleteStory(storyId);
        return "Story has been deleted";
    }

}
