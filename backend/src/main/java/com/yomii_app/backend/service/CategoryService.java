package com.yomii_app.backend.service;

import com.yomii_app.backend.dto.request.CategoryCreationRequest;
import com.yomii_app.backend.dto.request.CategoryUpdateRequest;
import com.yomii_app.backend.dto.request.UserCreationRequest;
import com.yomii_app.backend.dto.request.UserUpdateRequest;
import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.CategoryRepository;
import com.yomii_app.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

@Service
public class CategoryService {
    @Autowired
    private CategoryRepository categoryRepository;

    public Category createCategory(CategoryCreationRequest request){
        Category category = new Category();

        category.setName(request.getName());
        category.setDescription(request.getDescription());
        category.setSlug(toSlug(request.getName()));
        category.setStatus(request.getStatus());

        return categoryRepository.save(category);
    }
    private String toSlug(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replace('đ', 'd')
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
    }



    public List<Category> getCategories(){
        return categoryRepository.findAll();
    }

    public Category getCategory(Long id){
        return categoryRepository.findById(id).orElseThrow(()->new RuntimeException("Category not found"));
    }

    public Category updateCategory(Long categoryId, CategoryUpdateRequest request){
        Category category = getCategory(categoryId);

        category.setName(request.getName());
        category.setDescription(request.getDescription());
        category.setSlug(toSlug(request.getName()));
        if(category.getStatus()!=null){
            category.setStatus(request.getStatus());
        }
        return categoryRepository.save(category);
    }


    public void deleteCategory(Long categoryId){
        categoryRepository.deleteById(categoryId);
    }
}
