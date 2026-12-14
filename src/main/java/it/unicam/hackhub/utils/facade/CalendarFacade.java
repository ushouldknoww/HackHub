package it.unicam.hackhub.utils.facade;

import it.unicam.hackhub.model.dto.CallBookingRequest;
import it.unicam.hackhub.model.dto.requestdto.CallBookingResult;
import it.unicam.hackhub.utils.adapters.ICalendarAdapter;
import org.springframework.stereotype.Service;

/**
 * Facade over the calendar integration: resolves the mentor's OAuth token and delegates event creation
 * to the profile-specific {@link ICalendarAdapter}.
 */
@Service
public class CalendarFacade implements ICalendarService {

    private final GoogleOAuthTokenStore tokenStore;
    private final ICalendarAdapter calendarAdapter;

    public CalendarFacade(GoogleOAuthTokenStore tokenStore, ICalendarAdapter calendarAdapter) {
        this.tokenStore = tokenStore;
        this.calendarAdapter = calendarAdapter;
    }

    @Override
    public CallBookingResult scheduleCall(CallBookingRequest request) {

        if (request == null) {
            return CallBookingResult.fail("The call booking request is missing");
        }

        CalendarEventSpec spec = new CalendarEventSpec(
                request.getTitle(),
                request.getDescription(),
                request.getStartsAt(),
                request.getDuration(),
                request.getAttendeeEmail()
        );

        String accessToken = tokenStore.findAccessTokenByStaffProfileId(request.getMentor());

        if (accessToken == null || accessToken.isBlank()) {
            return CallBookingResult.fail("No calendar access token found: the mentor must connect a Google account first");
        }

        return calendarAdapter.createMeetEvent(accessToken, "primary", spec);
    }
}