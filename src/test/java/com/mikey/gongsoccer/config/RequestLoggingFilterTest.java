package com.mikey.gongsoccer.config;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// The filter on its own, for cases the API can't easily produce
@ExtendWith(OutputCaptureExtension.class)
class RequestLoggingFilterTest {
    private final RequestLoggingFilter filter = new RequestLoggingFilter();

    @Test
    void logsExceptionAs500AndRethrows(CapturedOutput output) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/games/7/register");

        assertThatThrownBy(() -> filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(output.getOut()).containsPattern("POST\\s+/api/games/7/register\\s+500\\s+\\d+ ms");
    }

    @Test
    void keepsErrorStatusSetBeforeException(CapturedOutput output) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/games");

        assertThatThrownBy(() -> filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
            ((HttpServletResponse) res).setStatus(503);
            throw new ServletException("down");
        })).isInstanceOf(ServletException.class);

        assertThat(output.getOut()).containsPattern("GET\\s+/api/games\\s+503\\s+\\d+ ms");
    }

    @Test
    void stripsContextPath(CapturedOutput output) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/app/api/games");
        request.setContextPath("/app");
        request.setQueryString("status=PLAYED");

        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> { });

        assertThat(output.getOut()).containsPattern("GET\\s+/api/games\\s+200\\s+\\d+ ms")
                .doesNotContain("status=PLAYED");
    }

    @Test
    void skipsUploads(CapturedOutput output) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/uploads/avatars/me.png");

        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> { });

        assertThat(output.getOut()).doesNotContain(RequestLoggingFilter.LOGGER_NAME);
    }

    @Test
    void onByDefaultAndOffWithProperty() {
        ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(RequestLoggingConfig.class);

        runner.run(context -> assertThat(context).hasSingleBean(FilterRegistrationBean.class));
        runner.withPropertyValues("app.request-logging.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(FilterRegistrationBean.class));
    }
}
