package com.yomii_app.backend.payment;

import com.yomii_app.backend.api.ReadingApiController;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

// GM24: tặng xu cho truyện
@RestController
@RequestMapping("/api/v1")
public class DonationApiController {
    private final DonationService donations;

    public DonationApiController(DonationService donations) {
        this.donations = donations;
    }

    public record DonateRequest(Integer coins, String message) {}

    // Xem công khai; đăng nhập thì kèm số xu mình đã ủng hộ
    @GetMapping("/stories/{id}/supporters")
    public DonationService.Supporters supporters(@PathVariable Long id, Authentication authentication) {
        return donations.supporters(id, ReadingApiController.viewer(authentication));
    }

    @PostMapping("/stories/{id}/donations")
    public DonationService.Donated donate(@PathVariable Long id, @RequestBody(required = false) DonateRequest body,
                                          Authentication authentication) {
        String viewer = ReadingApiController.viewer(authentication);
        if (viewer == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập.");
        return donations.donate(viewer, id, body == null ? null : body.coins(), body == null ? null : body.message());
    }
}
