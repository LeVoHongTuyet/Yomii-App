package com.yomii_app.backend.service;

import com.yomii_app.backend.dto.request.FavoriteCreationRequest;
import com.yomii_app.backend.dto.request.FavoriteUpdateRequest;
import com.yomii_app.backend.entity.Favorite;
import com.yomii_app.backend.repository.FavoriteRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class FavoriteService {
    @Autowired
    private FavoriteRepository favoriteRepository;

    @Autowired
    private UserService userService;

    @Autowired
    private StoryService storyService;

    public Favorite createFavorite(FavoriteCreationRequest request){
        Favorite favorite = new Favorite();

        favorite.setUser(userService.getUser(request.getUserId()));
        favorite.setStory(storyService.getStory(request.getStoryId()));

        return favoriteRepository.save(favorite);
    }

    public List<Favorite> getFavorites(){
        return favoriteRepository.findAll();
    }

    public Favorite getFavorite(Long id){
        return favoriteRepository.findById(id).orElseThrow(()->new RuntimeException("Favorite not found"));
    }

    public Favorite updateFavorite(Long favoriteId, FavoriteUpdateRequest request){
        Favorite favorite = getFavorite(favoriteId);

        favorite.setUser(userService.getUser(request.getUserId()));
        favorite.setStory(storyService.getStory(request.getStoryId()));

        return favoriteRepository.save(favorite);
    }

    public void deleteFavorite(Long favoriteId){
        favoriteRepository.deleteById(favoriteId);
    }
}
