package com.yomii_app.backend.controller;

import com.yomii_app.backend.dto.request.CategoryCreationRequest;
import com.yomii_app.backend.dto.request.CategoryUpdateRequest;
import com.yomii_app.backend.dto.request.UserCreationRequest;
import com.yomii_app.backend.dto.request.UserUpdateRequest;
import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.service.CategoryService;
import com.yomii_app.backend.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/category")
public class CategoryController {
    @Autowired
    private CategoryService categoryService;

    @PostMapping
    Category createCategory(@RequestBody CategoryCreationRequest request){
    return categoryService.createCategory(request);
    }

    @GetMapping
    List<Category> getCategories(){
        return categoryService.getCategories();
    }

    @GetMapping("/{categoryId}")
    Category getCategory(@PathVariable("categoryId") Long categoryId){
        return categoryService.getCategory(categoryId);
    }


    @PutMapping("/{categoryId}")
    Category updateCategory(@PathVariable Long categoryId, @RequestBody CategoryUpdateRequest request){
        return categoryService.updateCategory(categoryId,request);
    }


    @DeleteMapping("/{categoryId}")
    String deleteCategory(@PathVariable Long categoryId){
        categoryService.deleteCategory(categoryId);
        return "Category has been deleted";
    }

}
