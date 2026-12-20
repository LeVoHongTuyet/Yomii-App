package com.yomii_app.backend;

import com.yomii_app.backend.controller.*;
import com.yomii_app.backend.dto.request.*;
import com.yomii_app.backend.entity.*;
import com.yomii_app.backend.repository.*;
import com.yomii_app.backend.service.*;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RemainingFormValidationTests {
    private MockMvc mvc;
    private StoryRepository storyRepository;
    private StoryService storyService;
    private ChapterPageService pageService;
    private CategoryRepository categoryRepository;
    private CategoryService categoryService;
    private ChapterRepository chapterRepository;
    private ChapterService chapterService;
    private UserRepository userRepository;
    private UserService userService;
    private CommentRepository commentRepository;
    private CommentService commentService;
    private FavoriteRepository favoriteRepository;
    private FavoriteService favoriteService;
    private ReadingHistoryRepository readingHistoryRepository;
    private ReadingHistoryService readingHistoryService;
    private Story story;
    private Chapter chapter;
    private User user;

    @BeforeEach void setUp() {
        storyRepository = mock(StoryRepository.class);
        storyService = new StoryService();
        ReflectionTestUtils.setField(storyService, "storyRepository", storyRepository);
        pageService = mock(ChapterPageService.class);
        categoryRepository = mock(CategoryRepository.class);
        when(categoryRepository.save(any(Category.class))).thenAnswer(call -> call.getArgument(0));
        categoryService = new CategoryService();
        ReflectionTestUtils.setField(categoryService, "categoryRepository", categoryRepository);
        ReflectionTestUtils.setField(categoryService, "storyRepository", storyRepository);
        chapterRepository = mock(ChapterRepository.class);
        when(chapterRepository.save(any(Chapter.class))).thenAnswer(call -> call.getArgument(0));
        chapterService = new ChapterService();
        ReflectionTestUtils.setField(chapterService, "chapterRepository", chapterRepository);
        ReflectionTestUtils.setField(chapterService, "storyRepository", storyRepository);
        ReflectionTestUtils.setField(chapterService, "chapterPageRepository", mock(ChapterPageRepository.class));
        ReflectionTestUtils.setField(chapterService, "readingHistoryRepository", mock(com.yomii_app.backend.repository.ReadingHistoryRepository.class));
        when(storyRepository.findByIdForChapterUpdate(anyLong()))
                .thenAnswer(call -> storyRepository.findById(call.getArgument(0)));
        userRepository = mock(UserRepository.class);
        when(userRepository.save(any(User.class))).thenAnswer(call -> call.getArgument(0));
        userService = new UserService();
        ReflectionTestUtils.setField(userService, "passwordEncoder", new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder());
        ReflectionTestUtils.setField(userService, "userRepository", userRepository);
        commentRepository = mock(CommentRepository.class);
        when(commentRepository.save(any(Comment.class))).thenAnswer(call -> call.getArgument(0));
        commentService = new CommentService();
        ReflectionTestUtils.setField(commentService, "commentRepository", commentRepository);
        favoriteRepository = mock(FavoriteRepository.class);
        when(favoriteRepository.saveAndFlush(any(Favorite.class))).thenAnswer(call -> call.getArgument(0));
        favoriteService = new FavoriteService();
        ReflectionTestUtils.setField(favoriteService, "favoriteRepository", favoriteRepository);
        readingHistoryRepository = mock(ReadingHistoryRepository.class);
        when(readingHistoryRepository.save(any(ReadingHistory.class))).thenAnswer(call -> call.getArgument(0));
        readingHistoryService = new ReadingHistoryService();
        ReflectionTestUtils.setField(readingHistoryService, "readingHistoryRepository", readingHistoryRepository);
        ReflectionTestUtils.setField(chapterService, "storyService", storyService);
        ReflectionTestUtils.setField(commentService, "userService", userService);
        ReflectionTestUtils.setField(commentService, "storyService", storyService);
        ReflectionTestUtils.setField(favoriteService, "userService", userService);
        ReflectionTestUtils.setField(favoriteService, "storyService", storyService);
        ReflectionTestUtils.setField(readingHistoryService, "userService", userService);
        ReflectionTestUtils.setField(readingHistoryService, "storyService", storyService);
        ReflectionTestUtils.setField(readingHistoryService, "chapterService", chapterService);
        ReflectionTestUtils.setField(readingHistoryService, "chapterPageService", pageService);
        story = new Story(); story.setId(1L); story.setTitle("Truyện A");
        when(storyRepository.findById(1L)).thenReturn(Optional.of(story));
        when(storyRepository.findByDeletedAtIsNull()).thenReturn(List.of(story));
        user = new User(); user.setId("user-1"); user.setUsername("reader");
        user.setPassword("stored-password"); user.setFirstName("Tên cũ"); user.setDob(LocalDate.of(2000, 1, 1));
        when(userRepository.findById("user-1")).thenReturn(Optional.of(user));
        when(userRepository.findByDeletedAtIsNull()).thenReturn(List.of(user));
        chapter = new Chapter(); chapter.setId(21L); chapter.setStory(story);
        chapter.setTitle("Chương cũ"); chapter.setChapterNumber(1L); chapter.setPublished(true);
        when(chapterRepository.findById(21L)).thenReturn(Optional.of(chapter));
        when(chapterRepository.findByDeletedAtIsNull()).thenReturn(List.of(chapter));
        // Danh sách chương theo truyện được chia trang (Q3)
        when(chapterRepository.findByStory_IdAndDeletedAtIsNull(eq(1L), any()))
                .thenAnswer(call -> new org.springframework.data.domain.PageImpl<>(List.of(chapter), call.getArgument(1), 1));
        var page = new ChapterPage(); page.setPageNumber(1); page.setChapter(chapter);
        when(pageService.getChapterPages(21L)).thenReturn(List.of(page));
        var category = new Category(); category.setId(11L); category.setName("Thể loại cũ"); category.setStatus(true);
        when(categoryRepository.findById(11L)).thenReturn(Optional.of(category));
        when(categoryRepository.findByDeletedAtIsNull()).thenReturn(List.of(category));
        var comment = new Comment(); comment.setId(31L); comment.setUser(user); comment.setStory(story);
        comment.setContent("Bình luận cũ"); comment.setStatus(true);
        when(commentRepository.findById(31L)).thenReturn(Optional.of(comment));
        when(commentRepository.findByDeletedAtIsNull()).thenReturn(List.of(comment));
        var favorite = new Favorite(); favorite.setId(41L); favorite.setUser(user); favorite.setStory(story);
        when(favoriteRepository.findById(41L)).thenReturn(Optional.of(favorite));
        when(favoriteRepository.findByDeletedAtIsNull()).thenReturn(List.of(favorite));
        var readingHistory = new ReadingHistory(); readingHistory.setId(51L);
        readingHistory.setUser(user); readingHistory.setStory(story); readingHistory.setChapter(chapter); readingHistory.setPageNumber(1);
        when(readingHistoryRepository.findById(51L)).thenReturn(Optional.of(readingHistory));
        when(readingHistoryRepository.findByDeletedAtIsNull()).thenReturn(List.of(readingHistory));
        var categoryController = new CategoryController();
        ReflectionTestUtils.setField(categoryController, "categoryService", categoryService);

        var chapterController = new ChapterController();
        ReflectionTestUtils.setField(chapterController, "chapterService", chapterService);
        ReflectionTestUtils.setField(chapterController, "storyService", storyService);
        var userController = new UserController();
        ReflectionTestUtils.setField(userController, "userService", userService);

        var commentController = new CommentController();
        ReflectionTestUtils.setField(commentController, "commentService", commentService);
        ReflectionTestUtils.setField(commentController, "userService", userService);
        ReflectionTestUtils.setField(commentController, "storyService", storyService);
        var favoriteController = new FavoriteController();
        ReflectionTestUtils.setField(favoriteController, "favoriteService", favoriteService);
        ReflectionTestUtils.setField(favoriteController, "userService", userService);
        ReflectionTestUtils.setField(favoriteController, "storyService", storyService);
        var readingHistoryController = new ReadingHistoryController();
        ReflectionTestUtils.setField(readingHistoryController, "readingHistoryService", readingHistoryService);
        var templates = new ClassLoaderTemplateResolver();
        templates.setPrefix("templates/"); templates.setSuffix(".html");
        templates.setTemplateMode("HTML"); templates.setCharacterEncoding("UTF-8");
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(templates);
        var views = new ThymeleafViewResolver(); views.setTemplateEngine(engine); views.setCharacterEncoding("UTF-8");
        mvc = MockMvcBuilders.standaloneSetup(categoryController, chapterController, userController, commentController, favoriteController, readingHistoryController)
                .setViewResolvers(views).build();
    }

    @Test void allPagesRenderWithExistingDataAndEmptyCreateForms() throws Exception {
        for (String page : List.of("categories", "chapters", "users", "comments", "favorites", "reading-histories")) {
            mvc.perform(get("/admin/" + page)).andExpect(status().isOk());
        }
    }

    @Test void emptyCreateFormsReturnErrorsAndOpenTheCorrectModal() throws Exception {
        mvc.perform(post("/admin/categories"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("formError"))
                .andExpect(model().attribute("openModal", "createModal"));
        verify(categoryRepository, never()).save(any());
        mvc.perform(post("/admin/chapters"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("formError"))
                .andExpect(model().attribute("openModal", "createChapter"));
        verify(chapterRepository, never()).save(any());
        mvc.perform(post("/admin/favorites"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("formError"))
                .andExpect(model().attribute("openModal", "createFavorite"));
        verify(favoriteRepository, never()).saveAndFlush(any());
    }

    @Test void categoryAcceptsValidCreateAndUpdateForms() throws Exception {
        mvc.perform(post("/admin/categories")
                        .param("name", "Hành động")
                        .param("description", "Mô tả")
                        .param("status", "true"))
                .andExpect(redirectedUrl("/admin/categories"));
        mvc.perform(post("/admin/categories/11/update")
                        .param("name", "Hành động")
                        .param("description", "Mô tả")
                        .param("status", "true"))
                .andExpect(redirectedUrl("/admin/categories"));
        verify(categoryRepository, times(2)).save(any());
    }

    @Test void chapterAcceptsValidCreateAndUpdateForms() throws Exception {
        mvc.perform(post("/admin/chapters")
                        .param("storyId", "1")
                        .param("title", "Chương mới")
                        .param("chapterNumber", "1")
                        .param("published", "true"))
                .andExpect(redirectedUrl("/admin/chapters"));
        mvc.perform(post("/admin/chapters/21/update")
                        .param("storyId", "1")
                        .param("title", "Chương mới")
                        .param("chapterNumber", "1")
                        .param("published", "true"))
                .andExpect(redirectedUrl("/admin/chapters"));
        verify(chapterRepository, times(2)).save(any());
    }

    @Test void userAdminDoesNotAllowManualCreate() throws Exception {
        mvc.perform(post("/admin/users")).andExpect(status().isMethodNotAllowed());
        String html = mvc.perform(get("/admin/users")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertFalse(html.contains("createUser"));
        assertTrue(html.contains("viewUseruser-1"));
        assertTrue(html.contains("editUseruser-1"));
        assertTrue(html.contains("deleteUseruser-1"));
        verify(userRepository, never()).save(any());
    }

    @Test void userAcceptsValidUpdateForm() throws Exception {
        mvc.perform(post("/admin/users/user-1/update")
                        .param("username", "newuser")
                        .param("password", "secret123")
                        .param("firstName", "An")
                        .param("lastName", "Nguyễn")
                        .param("dob", "2000-01-01"))
                .andExpect(redirectedUrl("/admin/users"));
        verify(userRepository).save(user);
    }

    @Test void commentAdminDoesNotAllowManualCreate() throws Exception {
        mvc.perform(post("/admin/comments")).andExpect(status().isMethodNotAllowed());
        String html = mvc.perform(get("/admin/comments")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertFalse(html.contains("createComment"));
        assertTrue(html.contains("viewComment31"));
        assertTrue(html.contains("editComment31"));
        assertTrue(html.contains("deleteComment31"));
        verify(commentRepository, never()).save(any());
    }

    @Test void commentAcceptsValidUpdateForm() throws Exception {
        mvc.perform(post("/admin/comments/31/update")
                        .param("userId", "user-1")
                        .param("storyId", "1")
                        .param("content", "Bình luận mới")
                        .param("status", "true"))
                .andExpect(redirectedUrl("/admin/comments"));
        verify(commentRepository).save(any());
    }

    @Test void favoriteAcceptsValidCreateAndUpdateForms() throws Exception {
        mvc.perform(post("/admin/favorites")
                        .param("userId", "user-1")
                        .param("storyId", "1"))
                .andExpect(redirectedUrl("/admin/favorites"));
        mvc.perform(post("/admin/favorites/41/update")
                        .param("userId", "user-1")
                        .param("storyId", "1"))
                .andExpect(redirectedUrl("/admin/favorites"));
        verify(favoriteRepository, times(2)).saveAndFlush(any());
    }

    @Test void readingHistoryAdminDoesNotAllowManualCreateOrUpdate() throws Exception {
        mvc.perform(post("/admin/reading-histories")).andExpect(status().isMethodNotAllowed());
        mvc.perform(post("/admin/reading-histories/51/update")).andExpect(status().isNotFound());
        String html = mvc.perform(get("/admin/reading-histories")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertFalse(html.contains("createReadingHistory"));
        assertFalse(html.contains("editReadingHistory"));
        assertTrue(html.contains("viewReadingHistory51"));
        assertTrue(html.contains("deleteReadingHistory51"));
        verify(readingHistoryRepository, never()).save(any());
    }

    @Test void rejectedUpdateKeepsEnteredValuesAndStoredDataSeparate() throws Exception {
        String categoryHtml = mvc.perform(post("/admin/categories/11/update")
                        .param("name", "Tên mới").param("description", "x".repeat(256)).param("status", "false"))
                .andExpect(status().isOk()).andExpect(model().attribute("openModal", "editCategory11"))
                .andReturn().getResponse().getContentAsString();
        assertTrue(categoryHtml.contains("value=\"Tên mới\""));
        assertEquals("Thể loại cũ", categoryService.getCategory(11L).getName());
        String chapterHtml = mvc.perform(post("/admin/chapters/21/update")
                        .param("title", "Giữ tên mới").param("storyId", "1").param("published", "false")
                        .param("chapterNumber", "1.5"))
                .andExpect(status().isOk()).andExpect(model().attribute("openModal", "editChapter21"))
                .andReturn().getResponse().getContentAsString();
        assertTrue(chapterHtml.contains("value=\"Giữ tên mới\""));
        assertEquals("Chương cũ", chapter.getTitle());
        verify(categoryRepository, never()).save(any());
        verify(chapterRepository, never()).save(any());
    }

    @Test void invalidNumbersDatesAndBooleansRenderFormsInsteadOfErrorPages() throws Exception {
        mvc.perform(post("/admin/chapters").param("chapterNumber", "abc"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("formError"));
        mvc.perform(post("/admin/users/user-1/update").param("dob", "not-a-date"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("formError"));
        mvc.perform(post("/admin/categories").param("status", "invalid"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("formError"));
        mvc.perform(post("/admin/favorites").param("storyId", "abc"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("formError"));
    }

    @Test void userErrorsDoNotEchoPasswordsAndBlankUpdatePasswordKeepsOldPassword() throws Exception {
        String html = mvc.perform(post("/admin/users/user-1/update").param("password", "secret123")
                        .param("firstName", "A".repeat(101)).param("dob", "2000-01-01"))
                .andExpect(status().isOk()).andExpect(model().attribute("openModal", "editUseruser-1"))
                .andReturn().getResponse().getContentAsString();
        assertFalse(html.contains("secret123"));
        mvc.perform(post("/admin/users/user-1/update").param("password", "").param("firstName", "Tên mới"))
                .andExpect(redirectedUrl("/admin/users"));
        assertEquals("stored-password", user.getPassword());
    }

    @Test void validatesBoundariesAndOnlyAllowsExistingActiveSelections() {
        assertDoesNotThrow(() -> categoryService.validateCategory("A".repeat(200), "B".repeat(255), true));
        assertThrows(IllegalArgumentException.class, () -> categoryService.validateCategory(" ", null, true));
        assertThrows(IllegalArgumentException.class, () -> categoryService.validateCategory("A".repeat(201), null, true));
        assertThrows(IllegalArgumentException.class, () -> chapterService.validateChapter(1L, "A", 0L, true));
        assertThrows(IllegalArgumentException.class, () -> commentService.validateComment("user-1", 1L, "  ", true));
        assertThrows(IllegalArgumentException.class, () -> commentService.validateComment("user-1", 1L, "A".repeat(256), true));
        assertThrows(IllegalArgumentException.class, () -> userService.validateUser("12345", null, null, null));
        // Q10: cùng quy tắc với app, 8–72 ký tự và tối đa 72 byte
        assertThrows(IllegalArgumentException.class, () -> userService.validateUser("1234567", null, null, null));
        assertDoesNotThrow(() -> userService.validateUser("12345678", null, null, null));
        assertDoesNotThrow(() -> userService.validateUser("a".repeat(72), null, null, null));
        assertThrows(IllegalArgumentException.class, () -> userService.validateUser("a".repeat(73), null, null, null));
        assertThrows(IllegalArgumentException.class, () -> userService.validateUser("ệ".repeat(30), null, null, null));
        assertThrows(IllegalArgumentException.class, () -> userService.validateUser("secret123", null, null, LocalDate.now().plusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> favoriteService.validateFavorite("user-1", 999L));
        user.setDeletedAt(LocalDateTime.now());
        assertThrows(IllegalArgumentException.class, () -> favoriteService.validateFavorite("user-1", 1L));
        assertThrows(IllegalArgumentException.class, () -> commentService.validateComment("user-1", 1L, "Nội dung", true));
    }

    @Test void historyRejectsWrongChapterAndNonexistentPage() {
        assertThrows(IllegalArgumentException.class,
                () -> readingHistoryService.validateReadingHistory("user-1", 1L, 21L, 99));
        var otherStory = new Story(); otherStory.setId(2L);
        chapter.setStory(otherStory);
        assertThrows(IllegalArgumentException.class,
                () -> readingHistoryService.validateReadingHistory("user-1", 1L, 21L, 1));
        verify(readingHistoryRepository, never()).save(any());
    }
    @Test void chapterOperationsKeepStoryContextAndErrorsKeepInput() throws Exception {
        mvc.perform(get("/admin/chapters").param("storyId", "1").flashAttr("openModal", "createChapter"))
                .andExpect(model().attribute("openModal", "createChapter"))
                .andExpect(model().attribute("returnStoryId", 1L))
                .andExpect(model().attribute("createForm", org.hamcrest.Matchers.hasProperty("published", org.hamcrest.Matchers.is(false))));
        mvc.perform(post("/admin/chapters").param("storyId", "1").param("returnStoryId", "1")
                        .param("title", "Chương mới").param("chapterNumber", "2").param("published", "false"))
                .andExpect(redirectedUrl("/admin/chapters?storyId=1"))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(post("/admin/chapters/21/update").param("storyId", "1").param("returnStoryId", "1")
                        .param("title", "Chương sửa").param("chapterNumber", "2").param("published", "false"))
                .andExpect(redirectedUrl("/admin/chapters?storyId=1"));
        mvc.perform(post("/admin/chapters").param("storyId", "1").param("returnStoryId", "1")
                        .param("title", "Giữ nội dung").param("chapterNumber", "abc").param("published", "false"))
                .andExpect(status().isOk()).andExpect(model().attribute("returnStoryId", 1L))
                .andExpect(model().attribute("openModal", "createChapter"))
                .andExpect(model().attribute("createForm", org.hamcrest.Matchers.hasProperty("title", org.hamcrest.Matchers.is("Giữ nội dung"))));
        mvc.perform(post("/admin/chapters/21/delete").param("returnStoryId", "1"))
                .andExpect(redirectedUrl("/admin/chapters?storyId=1"))
                .andExpect(flash().attributeExists("successMessage"));
    }
}
