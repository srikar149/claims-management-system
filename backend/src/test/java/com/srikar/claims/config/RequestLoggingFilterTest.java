package com.srikar.claims.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class RequestLoggingFilterTest {

    @Test
    void usesTheAuthenticatedUserAttribute() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setAttribute(RequestLoggingFilter.USER_ATTRIBUTE, "jdoe");
        assertThat(RequestLoggingFilter.resolveUser(req)).isEqualTo("jdoe");
    }

    @Test
    void anonymousWhenNoUser() {
        assertThat(RequestLoggingFilter.resolveUser(new MockHttpServletRequest())).isEqualTo("anonymous");
    }

    @Test
    void neverLogsTheAuthorizationHeader() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer eyJhbGciOiJIUzI1NiJ9.secret.token");
        assertThat(RequestLoggingFilter.resolveUser(req)).isEqualTo("anonymous");
    }

    @Test
    void stripsCharactersThatCouldForgeLogLines() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setAttribute(RequestLoggingFilter.USER_ATTRIBUTE, "evil\nERROR fake=1");
        assertThat(RequestLoggingFilter.resolveUser(req)).isEqualTo("evilERRORfake1");
        assertThat(RequestLoggingFilter.sanitize("x".repeat(80))).hasSize(50);
        assertThat(RequestLoggingFilter.sanitize("\n\t ")).isNull();
    }

    @Test
    void echoesSafeRequestIdOrGeneratesOne() throws Exception {
        RequestLoggingFilter filter = new RequestLoggingFilter();

        MockHttpServletRequest withId = new MockHttpServletRequest("GET", "/api/claims");
        withId.addHeader("X-Request-Id", "abc-123");
        MockHttpServletResponse res1 = new MockHttpServletResponse();
        filter.doFilter(withId, res1, new MockFilterChain());
        assertThat(res1.getHeader("X-Request-Id")).isEqualTo("abc-123");

        MockHttpServletResponse res2 = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", "/api/claims"), res2, new MockFilterChain());
        assertThat(res2.getHeader("X-Request-Id")).hasSize(8);
    }
}
