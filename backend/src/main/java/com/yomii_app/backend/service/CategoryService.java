package com.yomii_app.backend.service;

import com.yomii_app.backend.exception.ResourceNotFoundException;

import com.yomii_app.backend.dto.request.CategoryCreationRequest;
import com.yomii_app.backend.dto.request.CategoryUpdateRequest;
import com.yomii_app.backend.dto.request.UserUpdateRequest;
import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.CategoryRepository;
import com.yomii_app.backend.repository.StoryRepository;
import com.yomii_app.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.Objects;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class CategoryService {
    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private StoryRepository storyRepository;

    public Category createCategory(CategoryCreationRequest request){
        validateCategory(request.getName(), request.getDescription(), request.getStatus());
        checkDuplicateName(request.getName().strip(), null);
        Category category = new Category();

        category.setName(request.getName().strip());
        category.setDescription(request.getDescription());
        category.setSlug(uniqueSlug(request.getName().strip(), null));
        category.setStatus(request.getStatus());

        return categoryRepository.save(category);
    }
    private String toSlug(String name) {
        String slug = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replace('đ', 'd')
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        // Tên không có chữ Latin hay số (vd. "ヨミ物語") thì dùng "the-loai", uniqueSlug thêm -2, -3... (Q8)
        return slug.isEmpty() ? "the-loai" : slug;
    }



    public List<Category> getCategories(){
        return categoryRepository.findByDeletedAtIsNull();
    }

    public List<Category> getDeletedCategories() {
        return categoryRepository.findByDeletedAtIsNotNull();
    }

    public Category getCategory(Long id){
        return categoryRepository.findById(id).orElseThrow(()->new ResourceNotFoundException("Không tìm thấy dữ liệu đã chọn."));
    }

    public Category updateCategory(Long categoryId, CategoryUpdateRequest request){
        validateCategory(request.getName(), request.getDescription(), request.getStatus());
        Category category = getCategory(categoryId);
        if (!sameName(category.getName(), request.getName().strip())) {
            checkDuplicateName(request.getName().strip(), categoryId);
        }
        category.setName(request.getName().strip());
        category.setDescription(request.getDescription());
        category.setSlug(uniqueSlug(request.getName().strip(), categoryId));
        if(request.getStatus()!=null){
            category.setStatus(request.getStatus());
        }
        return categoryRepository.save(category);
    }


    public void deleteCategory(Long categoryId){
        Category category = getCategory(categoryId);
        long used = storyRepository.countByCategories_IdAndDeletedAtIsNull(categoryId);
        if (used > 0) {
            throw new IllegalStateException("Thể loại \"" + category.getName() + "\" đang được " + used
                    + " truyện sử dụng. Hãy gỡ thể loại khỏi các truyện đó, hoặc chuyển trạng thái sang Ẩn.");
        }
        category.setDeletedAt(LocalDateTime.now());
        categoryRepository.save(category);
    }

    public void deleteForceCategory(Long categoryId) {
        Category category = getCategory(categoryId);

        if (category.getDeletedAt() == null) {
            throw new IllegalStateException(
                    "Cần chuyển vào thùng rác trước khi xóa vĩnh viễn"
            );
        }

        if (storyRepository.existsByCategories_Id(categoryId)) {
            throw new IllegalStateException("Thể loại đang được truyện sử dụng. Vui lòng gỡ thể loại khỏi các truyện trước khi xóa vĩnh viễn.");
        }
        categoryRepository.delete(category);
    }

    public void restoreCategory(Long categoryId) {
        Category category = getCategory(categoryId);

        category.setDeletedAt(null);

        categoryRepository.save(category);
    }


    // Kiểm tra dữ liệu form trước khi thay đổi bản ghi
    public void validateCategory(String name, String description, Boolean status) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Tên thể loại không được để trống hoặc chỉ có khoảng trắng.");
        }
        if (name.length() > 200) {
            throw new IllegalArgumentException("Tên thể loại tối đa 200 ký tự.");
        }
        if (description != null && description.length() > 255) {
            throw new IllegalArgumentException("Mô tả tối đa 255 ký tự.");
        }
        if (status == null) {
            throw new IllegalArgumentException("Vui lòng chọn trạng thái thể loại.");
        }
    }

    // So trong Java vì collation của MySQL coi "Ma" và "Má" là giống nhau
    private boolean sameName(String first, String second) {
        return first != null && Normalizer.normalize(first, Normalizer.Form.NFC)
                .equalsIgnoreCase(Normalizer.normalize(second, Normalizer.Form.NFC));
    }

    private void checkDuplicateName(String name, Long excludedId) {
        if (categoryRepository.findByNameIgnoreCase(name).stream()
                .anyMatch(other -> !Objects.equals(other.getId(), excludedId) && sameName(other.getName(), name))) {
            throw new IllegalArgumentException("Tên thể loại đã tồn tại (kể cả trong thùng rác).");
        }
    }

    private String uniqueSlug(String name, Long excludedId) {
        String base = toSlug(name);
        String slug = base;
        for (int i = 2; categoryRepository.findBySlug(slug).stream()
                .anyMatch(other -> !Objects.equals(other.getId(), excludedId)); i++) {
            slug = base + "-" + i;
        }
        return slug;
    }

    // Số truyện đang dùng của từng thể loại, dùng cho danh sách thể loại
    public java.util.Map<Long, Long> countStoriesPerCategory() {
        java.util.Map<Long, Long> counts = new java.util.HashMap<>();
        for (Object[] row : storyRepository.countStoriesPerCategory()) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return counts;
    }
}
