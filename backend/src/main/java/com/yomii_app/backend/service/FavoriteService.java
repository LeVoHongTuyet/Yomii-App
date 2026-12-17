package com.yomii_app.backend.service;

import com.yomii_app.backend.dto.request.FavoriteCreationRequest;
import com.yomii_app.backend.dto.request.FavoriteUpdateRequest;
import com.yomii_app.backend.entity.Favorite;
import com.yomii_app.backend.repository.FavoriteRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.time.LocalDateTime;

@Service
public class FavoriteService {
    @Autowired
    private FavoriteRepository favoriteRepository;

    @Autowired
    private UserService userService;

    @Autowired
    private StoryService storyService;

    public Favorite createFavorite(FavoriteCreationRequest request){
        validateFavorite(request.getUserId(), request.getStoryId());
        checkNotDuplicate(request.getUserId(), request.getStoryId());
        Favorite favorite = new Favorite();

        favorite.setUser(userService.getUser(request.getUserId()));
        favorite.setStory(storyService.getStory(request.getStoryId()));

        return favoriteRepository.save(favorite);
    }

    public List<Favorite> getFavorites(){
        return favoriteRepository.findByDeletedAtIsNull();
    }

    public Favorite getFavorite(Long id){
        return favoriteRepository.findById(id).orElseThrow(()->new IllegalArgumentException("Không tìm thấy dữ liệu đã chọn."));
    }

    public Favorite updateFavorite(Long favoriteId, FavoriteUpdateRequest request){
        validateFavorite(request.getUserId(), request.getStoryId());
        Favorite favorite = getFavorite(favoriteId);
        // Chỉ kiểm tra trùng khi đổi người dùng hoặc truyện
        if (favorite.getUser() == null || favorite.getStory() == null
                || !favorite.getUser().getId().equals(request.getUserId())
                || !favorite.getStory().getId().equals(request.getStoryId())) {
            checkNotDuplicate(request.getUserId(), request.getStoryId());
        }

        favorite.setUser(userService.getUser(request.getUserId()));
        favorite.setStory(storyService.getStory(request.getStoryId()));

        return favoriteRepository.save(favorite);
    }

    public void deleteFavorite(Long favoriteId){
        Favorite favorite = getFavorite(favoriteId);
        favorite.setDeletedAt(LocalDateTime.now());
        favoriteRepository.save(favorite);
    }
    public List<Favorite> getDeletedFavorites() {
        return favoriteRepository.findByDeletedAtIsNotNull();
    }

    public void deleteForceFavorite(Long favoriteId) {
        Favorite favorite = getFavorite(favoriteId);

        if (favorite.getDeletedAt() == null) {
            throw new IllegalStateException(
                    "Cần chuyển vào thùng rác trước khi xóa vĩnh viễn"
            );
        }

        favoriteRepository.delete(favorite);
    }

    public void restoreFavorite(Long favoriteId) {
        Favorite favorite = getFavorite(favoriteId);
        if (favorite.getStory() != null && favorite.getStory().getDeletedAt() != null) {
            throw new IllegalStateException("Truyện đang trong thùng rác. Hãy khôi phục truyện trước.");
        }

        favorite.setDeletedAt(null);

        favoriteRepository.save(favorite);
    }
    // Kiểm tra dữ liệu form trước khi thay đổi bản ghi
    public void validateFavorite(String userId, Long storyId) {
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("Vui lòng chọn người dùng.");
        }
        if (storyId == null || storyId < 1) {
            throw new IllegalArgumentException("Vui lòng chọn truyện.");
        }
        if (userService.getUser(userId).getDeletedAt() != null) {
            throw new IllegalArgumentException("Vui lòng chọn người dùng chưa bị xóa.");
        }
        if (storyService.getStory(storyId).getDeletedAt() != null) {
            throw new IllegalArgumentException("Vui lòng chọn truyện chưa bị xóa.");
        }
    }

    private void checkNotDuplicate(String userId, Long storyId) {
        if (favoriteRepository.existsByUser_IdAndStory_Id(userId, storyId)) {
            throw new IllegalArgumentException("Người dùng đã yêu thích truyện này (kể cả trong thùng rác).");
        }
    }
}
