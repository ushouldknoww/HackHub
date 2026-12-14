package it.unicam.hackhub.utils.facade;

import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Profile;

@Service
@Profile("local")
public class DummyGoogleOAuthTokenStore implements GoogleOAuthTokenStore {

    @Override
    public String findAccessTokenByStaffProfileId(Long staffProfileId) {
        return "mock_google_token_12345";
    }
}