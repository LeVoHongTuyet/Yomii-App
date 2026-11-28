package com.yomii_app.backend.controller;

import com.yomii_app.backend.dto.request.FavoriteCreationRequest;
import com.yomii_app.backend.dto.request.FavoriteUpdateRequest;
import com.yomii_app.backend.entity.Favorite;
import com.yomii_app.backend.service.FavoriteService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/favorite")
public class FavoriteController {
    @Autowired
    private FavoriteService favoriteService;

    @PostMapping
    Favorite createFavorite(@RequestBody FavoriteCreationRequest request){
        return favoriteService.createFavorite(request);
    }

    @GetMapping
    List<Favorite> getFavorites(){
        return favoriteService.getFavorites();
    }

    @GetMapping("/{favoriteId}")
    Favorite getFavorite(@PathVariable("favoriteId") Long favoriteId){
        return favoriteService.getFavorite(favoriteId);
    }

    @PutMapping("/{favoriteId}")
    Favorite updateFavorite(@PathVariable Long favoriteId, @RequestBody FavoriteUpdateRequest request){
        return favoriteService.updateFavorite(favoriteId,request);
    }

    @DeleteMapping("/{favoriteId}")
    String deleteFavorite(@PathVariable Long favoriteId){
        favoriteService.deleteFavorite(favoriteId);
        return "Favorite has been deleted";
    }
}
