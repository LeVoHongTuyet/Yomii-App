package com.yomii_app.backend.service;

import com.yomii_app.backend.dto.request.CategoryCreationRequest;
import com.yomii_app.backend.dto.request.CategoryUpdateRequest;
import com.yomii_app.backend.dto.request.StoryCreationRequest;
import com.yomii_app.backend.dto.request.StoryUpdateRequest;
import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.CategoryRepository;
import com.yomii_app.backend.repository.StoryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

@Service
public class StoryService {
    @Autowired
    private StoryRepository storyRepository;

    public Story createStory(StoryCreationRequest request){
        Story story = new Story();

        story.setTitle(request.getTitle());
        story.setDescription(request.getDescription());
        story.setSlug(toSlug(request.getTitle()));
        story.setStatus(request.getStatus());
        story.setAuthorName(request.getAuthorName());
        story.setCoverImage(request.getCoverImage());
        story.setPublished(request.getPublished());
        story.setViewCount(request.getViewCount());

        return storyRepository.save(story);
    }
    private String toSlug(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replace('đ', 'd')
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
    }



    public List<Story> getStories(){
        return storyRepository.findAll();
    }

    public Story getStory(Long id){
        return storyRepository.findById(id).orElseThrow(()->new RuntimeException("Story not found"));
    }

    public Story updateStory(Long storyId, StoryUpdateRequest request){
        Story story = getStory(storyId);

        story.setTitle(request.getTitle());
        story.setDescription(request.getDescription());
        story.setSlug(toSlug(request.getTitle()));
        story.setPublished(request.getPublished());
        story.setCoverImage(request.getCoverImage());
        story.setAuthorName(request.getAuthorName());
        if(story.getStatus()!=null){
            story.setStatus(request.getStatus());
        }
        return storyRepository.save(story);
    }


    public void deleteStory(Long storyId){
        storyRepository.deleteById(storyId);
    }
}
