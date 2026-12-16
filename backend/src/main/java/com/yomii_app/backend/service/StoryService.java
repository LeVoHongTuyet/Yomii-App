package com.yomii_app.backend.service;

import com.yomii_app.backend.dto.request.StoryCreationRequest;
import com.yomii_app.backend.dto.request.StoryUpdateRequest;
import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.CategoryRepository;
import com.yomii_app.backend.repository.StoryRepository;
import com.yomii_app.backend.repository.ChapterRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import java.text.Normalizer;
import java.util.List;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Set;
import java.util.LinkedHashSet;

@Service
public class StoryService {
    @Autowired
    private StoryRepository storyRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ChapterRepository chapterRepository;

    public List<Category> getSelectableCategories() {
        return categoryRepository.findByDeletedAtIsNullAndStatusTrueOrderByNameAsc();
    }

    public Set<Category> validateCategories(Set<Long> categoryIds, Set<Long> existingIds) {
        if (categoryIds == null || categoryIds.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng chọn ít nhất một thể loại.");
        }
        if (categoryIds.stream().anyMatch(id -> id == null || id < 1)) {
            throw new IllegalArgumentException("Thể loại đã chọn không hợp lệ.");
        }
        List<Category> categories = categoryRepository.findAllById(categoryIds);
        if (categories.size() != categoryIds.size()) {
            throw new IllegalArgumentException("Không tìm thấy thể loại đã chọn. Vui lòng chọn lại.");
        }
        for (Category category : categories) {
            if ((category.getDeletedAt() != null || !Boolean.TRUE.equals(category.getStatus()))
                    && !existingIds.contains(category.getId())) {
                throw new IllegalArgumentException("Vui lòng chọn thể loại đang hoạt động và chưa bị xóa.");
            }
        }
        return new LinkedHashSet<>(categories);
    }

    @Transactional
    public Story createStory(StoryCreationRequest request){
        validateStory(request.getTitle(), request.getAuthorName(), request.getDescription(),
                request.getStatus(), request.getPublished(), request.getViewCount());
        validateStoryFormat(request.getType(), request.getHasChapters(), request.getContent(), request.getPublished());
        Story story = new Story();
        story.setCategories(validateCategories(request.getCategoryIds(), Set.of()));

        story.setType(request.getType());
        story.setHasChapters(request.getHasChapters());
        story.setContent("NOVEL".equals(request.getType()) && !request.getHasChapters() ? request.getContent() : null);
        story.setTitle(request.getTitle().strip());
        story.setDescription(request.getDescription());
        story.setSlug(toSlug(request.getTitle().strip()));
        story.setStatus(request.getStatus());
        story.setAuthorName(request.getAuthorName() == null ? null : request.getAuthorName().strip());
        story.setCoverImage(request.getCoverImage());
        story.setPublished(request.getPublished());
        story.setViewCount(request.getViewCount() == null ? 0L : request.getViewCount());

        return storyRepository.save(story);
    }
    // Kiểm tra dữ liệu form trước khi lưu hoặc tải ảnh lên
    public void validateStory(String title, String authorName, String description,
                              String status, Boolean published, Long viewCount) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Tên truyện không được để trống hoặc chỉ có khoảng trắng.");
        }
        if (title.length() > 200) {
            throw new IllegalArgumentException("Tên truyện tối đa 200 ký tự.");
        }
        if (authorName != null && authorName.length() > 150) {
            throw new IllegalArgumentException("Tên tác giả tối đa 150 ký tự.");
        }
        if (description != null && description.length() > 255) {
            throw new IllegalArgumentException("Mô tả tối đa 255 ký tự.");
        }
        if (!"Đang cập nhật".equals(status) && !"Hoàn thành".equals(status)) {
            throw new IllegalArgumentException("Vui lòng chọn trạng thái Đang cập nhật hoặc Hoàn thành.");
        }
        if (published == null) {
            throw new IllegalArgumentException("Vui lòng chọn Đã đăng hoặc Bản nháp.");
        }
        if (viewCount != null && viewCount < 0) {
            throw new IllegalArgumentException("Lượt xem phải là số nguyên từ 0 trở lên.");
        }
    }

    public void validateStoryFormat(String type, Boolean hasChapters, String content, Boolean published) {
        if (!"COMIC".equals(type) && !"NOVEL".equals(type)) {
            throw new IllegalArgumentException("Vui lòng chọn Truyện tranh hoặc Tiểu thuyết.");
        }
        if (hasChapters == null || ("COMIC".equals(type) && !hasChapters)) {
            throw new IllegalArgumentException("Truyện tranh cần có chương. Hãy chọn cách chia chương hợp lệ.");
        }
        if ("NOVEL".equals(type) && !hasChapters && Boolean.TRUE.equals(published)
                && (content == null || content.isBlank())) {
            throw new IllegalArgumentException("Vui lòng nhập nội dung tiểu thuyết trước khi xuất bản.");
        }
    }

    public void validateStoryFormatChange(Long storyId, String type, Boolean hasChapters) {
        Story story = getStory(storyId);
        if ((!story.getType().equals(type) || !story.getHasChapters().equals(hasChapters))
                && ((story.getContent() != null && !story.getContent().isBlank())
                || chapterRepository.existsByStory_Id(storyId))) {
            throw new IllegalArgumentException("Truyện đã có nội dung hoặc chương (kể cả trong thùng rác), không thể đổi loại hoặc cách chia chương.");
        }
    }

    private String toSlug(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replace('đ', 'd')
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
    }



    //pagination: 10 truyện/trang, sắp xếp ID giảm dần để thứ tự ổn định.
    @Transactional(readOnly = true)
    public Page<Story> getStoryPage(String keyword, int page) {
        var pageable = PageRequest.of(Math.max(0, page), 10, Sort.by("id").descending());
        Page<Story> result = keyword == null || keyword.isBlank()
                ? storyRepository.findByDeletedAtIsNull(pageable)
                : storyRepository.findByDeletedAtIsNullAndTitleContainingIgnoreCase(keyword.strip(), pageable);
        if (result.getTotalPages() > 0 && page >= result.getTotalPages()) {
            return getStoryPage(keyword, result.getTotalPages() - 1);
        }
        result.getContent().forEach(story -> story.getCategories().size());
        return result;
    }

    //search: tìm theo một phần tên truyện, bỏ khoảng trắng ở hai đầu.
    public List<Story> searchStories(String keyword) {
        if (keyword == null || keyword.isBlank()) return getStories();
        return storyRepository.findByDeletedAtIsNullAndTitleContainingIgnoreCase(keyword.strip());
    }

    public List<Story> getStories(){
        return storyRepository.findByDeletedAtIsNull();
    }

    public Story getStory(Long id){
        return storyRepository.findById(id).orElseThrow(()->new IllegalArgumentException("Không tìm thấy truyện đã chọn."));
    }

    @Transactional
    public Story updateStory(Long storyId, StoryUpdateRequest request){
        validateStory(request.getTitle(), request.getAuthorName(), request.getDescription(),
                request.getStatus(), request.getPublished(), request.getViewCount());
        validateStoryFormat(request.getType(), request.getHasChapters(), request.getContent(), request.getPublished());
        validateStoryFormatChange(storyId, request.getType(), request.getHasChapters());
        Story story = getStory(storyId);
        Set<Category> categories = validateCategories(request.getCategoryIds(), story.getCategoryIds());
        story.getCategories().clear();
        story.getCategories().addAll(categories);

        story.setType(request.getType());
        story.setHasChapters(request.getHasChapters());
        story.setContent("NOVEL".equals(request.getType()) && !request.getHasChapters() ? request.getContent() : null);
        story.setTitle(request.getTitle().strip());
        story.setDescription(request.getDescription());
        story.setSlug(toSlug(request.getTitle().strip()));
        story.setPublished(request.getPublished());
        story.setCoverImage(request.getCoverImage());
        story.setAuthorName(request.getAuthorName() == null ? null : request.getAuthorName().strip());
        if (request.getViewCount() != null) {
            story.setViewCount(request.getViewCount());
        }
        if(request.getStatus()!=null){
            story.setStatus(request.getStatus());
        }
        return storyRepository.save(story);
    }


    public void deleteStory(Long storyId){
        Story story = getStory(storyId);
        story.setDeletedAt(LocalDateTime.now());
        storyRepository.save(story);
    }
    public List<Story> getDeletedStories() {
        return storyRepository.findByDeletedAtIsNotNull();
    }

    public void deleteForceStory(Long storyId) {
        Story story = getStory(storyId);

        if (story.getDeletedAt() == null) {
            throw new IllegalStateException(
                    "Cần chuyển vào thùng rác trước khi xóa vĩnh viễn"
            );
        }

        storyRepository.delete(story);
    }

    public void restoreStory(Long storyId) {
        Story story = getStory(storyId);

        story.setDeletedAt(null);

        storyRepository.save(story);
    }
}
