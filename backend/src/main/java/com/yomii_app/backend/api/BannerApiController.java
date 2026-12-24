package com.yomii_app.backend.api;

import com.yomii_app.backend.dto.api.ReadingDtos.StoryItem;
import com.yomii_app.backend.repository.BannerRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Banner đầu Trang chủ (GA8). Danh sách trống thì app tự chọn truyện nổi bật như trước.
@RestController
@RequestMapping("/api/v1")
public class BannerApiController {
    public record BannerItem(Long id, String image, StoryItem story) {}

    private final BannerRepository banners;
    private final ReadingApiService reading;

    public BannerApiController(BannerRepository banners, ReadingApiService reading) {
        this.banners = banners;
        this.reading = reading;
    }

    @GetMapping("/banners")
    @Transactional(readOnly = true)
    public List<BannerItem> banners() {
        return banners.visible().stream()
                .map(b -> new BannerItem(b.getId(), reading.absoluteUrl(b.getImageUrl()), reading.storyItem(b.getStory())))
                .toList();
    }
}
