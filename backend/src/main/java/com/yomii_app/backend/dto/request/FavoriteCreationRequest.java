package com.yomii_app.backend.dto.request;

public class FavoriteCreationRequest {
    private String userId;
    private Long storyId;

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public Long getStoryId() {
        return storyId;
    }

    public void setStoryId(Long storyId) {
        this.storyId = storyId;
    }
}
