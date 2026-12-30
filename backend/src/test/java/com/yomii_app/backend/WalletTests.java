package com.yomii_app.backend;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.regex.Pattern;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wallet;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "app.upload-dir=target/test-uploads"
})
@Transactional
class WalletTests {
    @Autowired WebApplicationContext context;
    MockMvc mvc;
    String token;

    @BeforeEach void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        json(post("/api/v1/auth/register"), "{'username':'buyer1','email':'buyer1@example.com','password':'buyer-pass-1'}")
                .andExpect(status().isCreated());
        String body = json(post("/api/v1/auth/login"), "{'username':'buyer1','password':'buyer-pass-1'}")
                .andReturn().getResponse().getContentAsString();
        var match = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(body);
        match.find();
        token = "Bearer " + match.group(1);
    }

    private ResultActions json(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
                               String body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body.replace('\'', '"')));
    }

    @Test void packagesArePublic() throws Exception {
        mvc.perform(get("/api/v1/coin-packages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(6)))
                .andExpect(jsonPath("$[2].id").value("xu300"))
                .andExpect(jsonPath("$[2].bonus").value(50))
                .andExpect(jsonPath("$[2].price").value(50000));
    }

    @Test void topUpAddsCoinsAndSendsUnreadNotification() throws Exception {
        mvc.perform(get("/api/v1/profile/notifications/unread").header("Authorization", token))
                .andExpect(jsonPath("$.unread").value(0));

        json(post("/api/v1/profile/coins/top-up").header("Authorization", token), "{'packageId':'xu300','method':'bank'}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.coins").value(350))
                .andExpect(jsonPath("$.receipt.code").value(matchesPattern("YM[0-9A-F]{8}")))
                .andExpect(jsonPath("$.receipt.method").value("Chuyển khoản ngân hàng"))
                .andExpect(jsonPath("$.receipt.price").value(50000));

        mvc.perform(get("/api/v1/profile").header("Authorization", token))
                .andExpect(jsonPath("$.coins").value(350));
        mvc.perform(get("/api/v1/profile/notifications").header("Authorization", token))
                .andExpect(jsonPath("$.unread").value(1))
                .andExpect(jsonPath("$.items[0].kind").value("TOP_UP"))
                .andExpect(jsonPath("$.items[0].read").value(false))
                .andExpect(jsonPath("$.items[0].body").value(containsString("350 xu (300 xu + 50 xu tặng)")));

        mvc.perform(post("/api/v1/profile/notifications/read").header("Authorization", token))
                .andExpect(jsonPath("$.unread").value(0));
        mvc.perform(get("/api/v1/profile/notifications").header("Authorization", token))
                .andExpect(jsonPath("$.unread").value(0))
                .andExpect(jsonPath("$.items[0].read").value(true));
    }

    @Test void rejectsUnknownPackageMethodAndGuests() throws Exception {
        json(post("/api/v1/profile/coins/top-up").header("Authorization", token), "{'packageId':'xu999','method':'bank'}")
                .andExpect(status().isBadRequest());
        json(post("/api/v1/profile/coins/top-up").header("Authorization", token), "{'packageId':'xu50','method':'cash'}")
                .andExpect(status().isBadRequest());
        json(post("/api/v1/profile/coins/top-up"), "{'packageId':'xu50','method':'bank'}")
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/profile").header("Authorization", token))
                .andExpect(jsonPath("$.coins").value(0));
    }
}
