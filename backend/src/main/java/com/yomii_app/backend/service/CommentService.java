package com.yomii_app.backend.service;

import com.yomii_app.backend.dto.request.CommentUpdateRequest;
import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.repository.CommentRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.time.LocalDateTime;

@Service
public class CommentService {
    @Autowired
    private CommentRepository commentRepository;
    @Autowired
    private com.yomii_app.backend.repository.ReportRepository reportRepository;
    @Autowired
    private com.yomii_app.backend.community.NoticeService noticeService;

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entityManager;

    @Autowired
    private UserService userService;

    @Autowired
    private StoryService storyService;

    public List<Comment> getComments(){
        return commentRepository.findByDeletedAtIsNull();
    }

    public Comment getComment(Long id){
        return commentRepository.findById(id).orElseThrow(()->new IllegalArgumentException("Không tìm thấy dữ liệu đã chọn."));
    }

    public Comment updateComment(Long commentId, CommentUpdateRequest request){
        Comment comment = getComment(commentId);
        // Bình luận luôn thuộc người viết và truyện ban đầu: admin chỉ sửa nội dung, trạng thái (Q15).
        // userId, storyId gửi lên (nếu có) bị bỏ qua.
        validateContent(request.getContent(), request.getStatus());
        boolean hiding = Boolean.TRUE.equals(comment.getStatus()) && Boolean.FALSE.equals(request.getStatus());
        comment.setContent(request.getContent().strip());
        comment.setStatus(request.getStatus());
        if (Boolean.TRUE.equals(request.getStatus())) comment.setFlagged(false);
        if (hiding) notifyHidden(comment);

        return commentRepository.save(comment);
    }

    // Báo người viết khi bình luận bị ẩn (GM11)
    public void notifyHidden(Comment comment) {
        String story = comment.getStory() == null ? "một truyện" : "truyện \"" + comment.getStory().getTitle() + "\"";
        noticeService.send(comment.getUser(), com.yomii_app.backend.entity.Notice.COMMENT_HIDDEN,
                "Bình luận của bạn đã bị ẩn",
                "Bình luận ở " + story + " bị ẩn vì không phù hợp: " + comment.getContent(),
                comment.getStory() == null ? null : comment.getStory().getId());
    }

    public void approveComment(Long commentId) {
        Comment comment = getComment(commentId);
        if (comment.getDeletedAt() != null) throw new IllegalArgumentException("Bình luận đang trong thùng rác.");
        comment.setStatus(true);
        comment.setFlagged(false);
        commentRepository.save(comment);
    }

    public void deleteComment(Long commentId){
        Comment comment = getComment(commentId);
        comment.setDeletedAt(LocalDateTime.now());
        commentRepository.save(comment);
    }
    public List<Comment> getDeletedComments() {
        return commentRepository.findByDeletedAtIsNotNull();
    }

    @org.springframework.transaction.annotation.Transactional
    public void deleteForceComment(Long commentId) {
        Comment comment = getComment(commentId);

        if (comment.getDeletedAt() == null) {
            throw new IllegalStateException(
                    "Cần chuyển vào thùng rác trước khi xóa vĩnh viễn"
            );
        }

        // Báo cáo về bình luận này không còn ý nghĩa khi bình luận bị xóa hẳn (GM4)
        // Trả lời (GM15) và lượt thích đi theo bình luận gốc
        for (Comment reply : entityManager.createQuery("select c from Comment c where c.parent.id = :id", Comment.class)
                .setParameter("id", commentId).getResultList()) {
            reportRepository.deleteByCommentId(reply.getId());
            removeLikes(reply.getId());
            entityManager.remove(reply);
        }
        reportRepository.deleteByCommentId(commentId);
        removeLikes(commentId);
        entityManager.flush();
        commentRepository.delete(comment);
    }

    private void removeLikes(Long commentId) {
        entityManager.createQuery("select l from CommentLike l where l.comment.id = :id", com.yomii_app.backend.entity.CommentLike.class)
                .setParameter("id", commentId).getResultList().forEach(entityManager::remove);
    }

    public void restoreComment(Long commentId) {
        Comment comment = getComment(commentId);
        if (comment.getStory() != null && comment.getStory().getDeletedAt() != null) {
            throw new IllegalStateException("Truyện đang trong thùng rác. Hãy khôi phục truyện trước.");
        }
        if (comment.getUser() != null && comment.getUser().getDeletedAt() != null) {
            throw new IllegalStateException("Người dùng đang trong thùng rác. Hãy khôi phục người dùng trước.");
        }

        comment.setDeletedAt(null);

        commentRepository.save(comment);
    }
    // Kiểm tra dữ liệu form trước khi thay đổi bản ghi
    public void validateComment(String userId, Long storyId, String content, Boolean status) {
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("Vui lòng chọn người dùng.");
        }
        if (storyId == null || storyId < 1) {
            throw new IllegalArgumentException("Vui lòng chọn truyện.");
        }
        validateContent(content, status);
        if (userService.getUser(userId).getDeletedAt() != null) {
            throw new IllegalArgumentException("Vui lòng chọn người dùng chưa bị xóa.");
        }
        if (storyService.getStory(storyId).getDeletedAt() != null) {
            throw new IllegalArgumentException("Vui lòng chọn truyện chưa bị xóa.");
        }
    }

    private void validateContent(String content, Boolean status) {
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("Nội dung bình luận không được để trống hoặc chỉ có khoảng trắng.");
        }
        if (content.length() > 255) {
            throw new IllegalArgumentException("Bình luận tối đa 255 ký tự.");
        }
        if (status == null) {
            throw new IllegalArgumentException("Vui lòng chọn trạng thái bình luận.");
        }
    }
}
