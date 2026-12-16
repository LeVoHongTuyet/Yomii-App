package com.yomii_app.backend.dto.request;

import java.util.LinkedHashSet;
import java.util.Set;

public class StoryUpdateRequest {
    private Set<Long> categoryIds = new LinkedHashSet<>();

    public Set<Long> getCategoryIds() {
        return categoryIds;
    }

    public void setCategoryIds(Set<Long> categoryIds) {
        this.categoryIds = categoryIds;
    }

    private String type = "COMIC";
    private Boolean hasChapters = true;
    private String content;

    private String title;
    private String slug;
    private String authorName;
    private String description;
    private String coverImage;
    private String status;
    private Boolean isPublished;
    private Long viewCount;

    public String getType() {
        return type == null ? "COMIC" : type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public Boolean getHasChapters() {
        return hasChapters == null ? true : hasChapters;
    }

    public void setHasChapters(Boolean hasChapters) {
        this.hasChapters = hasChapters;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public String getAuthorName() {
        return authorName;
    }

    public void setAuthorName(String authorName) {
        this.authorName = authorName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getCoverImage() {
        return coverImage;
    }

    public void setCoverImage(String coverImage) {
        this.coverImage = coverImage;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Boolean getPublished() {
        return isPublished;
    }

    public void setPublished(Boolean published) {
        isPublished = published;
    }

    public Long getViewCount() {
        return viewCount;
    }

    public void setViewCount(Long viewCount) {
        this.viewCount = viewCount;
    }
}
