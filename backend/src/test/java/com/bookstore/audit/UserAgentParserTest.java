package com.bookstore.audit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserAgentParserTest {

    private static final String CHROME_WINDOWS =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/154.0.0.0 Safari/537.36";
    private static final String EDGE_WINDOWS =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/154.0.0.0 Safari/537.36 Edg/154.0.0.0";
    private static final String CHROME_MAC =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/153.0.0.0 Safari/537.36";
    private static final String CHROME_ANDROID =
            "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/154.0.0.0 Mobile Safari/537.36";

    @Test
    @DisplayName("Chrome trên Windows nhận đúng tên và phiên bản lớn")
    void chromeOnWindows() {
        UserAgentParser.ClientInfo info = UserAgentParser.parse(CHROME_WINDOWS);
        assertThat(info.browser()).isEqualTo("Google Chrome 154");
        assertThat(info.os()).isEqualTo("Windows 10/11");
        assertThat(info.device()).isEqualTo("Máy tính");
    }

    @Test
    @DisplayName("Edge chứa chuỗi Chrome phải ra Edge chứ không phải Chrome")
    void edgeWinsOverChrome() {
        UserAgentParser.ClientInfo info = UserAgentParser.parse(EDGE_WINDOWS);
        assertThat(info.browser()).isEqualTo("Microsoft Edge 154");
        assertThat(info.os()).isEqualTo("Windows 10/11");
    }

    @Test
    @DisplayName("Chrome trên macOS không bị nhận nhầm là Safari")
    void chromeOnMac() {
        UserAgentParser.ClientInfo info = UserAgentParser.parse(CHROME_MAC);
        assertThat(info.browser()).isEqualTo("Google Chrome 153");
        assertThat(info.os()).isEqualTo("macOS 10.15.7");
    }

    @Test
    @DisplayName("Chrome trên Android là điện thoại")
    void chromeOnAndroid() {
        UserAgentParser.ClientInfo info = UserAgentParser.parse(CHROME_ANDROID);
        assertThat(info.browser()).isEqualTo("Google Chrome 154");
        assertThat(info.os()).isEqualTo("Android 10");
        assertThat(info.device()).isEqualTo("Điện thoại");
    }

    @Test
    @DisplayName("Safari thuần lấy phiên bản từ Version/")
    void pureSafari() {
        UserAgentParser.ClientInfo info = UserAgentParser.parse(
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4 Safari/605.1.15");
        assertThat(info.browser()).isEqualTo("Safari 17");
        assertThat(info.os()).isEqualTo("macOS 10.15.7");
    }

    @Test
    @DisplayName("Opera và Samsung Internet được ưu tiên trước Chrome")
    void otherChromiumBrowsers() {
        assertThat(UserAgentParser.parse(
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36 OPR/106.0.0.0")
                .browser()).isEqualTo("Opera 106");
        assertThat(UserAgentParser.parse(
                "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/23.0 Chrome/115.0.0.0 Mobile Safari/537.36")
                .browser()).isEqualTo("Samsung Internet 23");
    }

    @Test
    @DisplayName("Máy tính bảng không bị gọi là điện thoại")
    void tabletIsNotPhone() {
        UserAgentParser.ClientInfo info = UserAgentParser.parse(
                "Mozilla/5.0 (iPad; CPU OS 17_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4 Mobile/15E148 Safari/604.1");
        assertThat(info.device()).isEqualTo("Máy tính bảng");
        assertThat(info.os()).isEqualTo("iOS");
    }

    @Test
    @DisplayName("Bot và công cụ tự động không bị gọi nhầm là trình duyệt")
    void botsAndTools() {
        assertThat(UserAgentParser.parse(
                "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)").browser())
                .isEqualTo("Công cụ tự động");
        assertThat(UserAgentParser.parse("curl/8.4.0").browser()).isEqualTo("Công cụ tự động");
        assertThat(UserAgentParser.parse("node").browser()).isEqualTo("Công cụ tự động");
    }

    @Test
    @DisplayName("User-Agent rỗng hoặc null không làm nổ và vẫn hiển thị được")
    void blankIsSafe() {
        assertThat(UserAgentParser.parse(null).browser()).isNull();
        assertThat(UserAgentParser.parse(null).device()).isNull();
        assertThat(UserAgentParser.parse("   ").os()).isNull();
        assertThat(UserAgentParser.parse(null).display()).isEqualTo("Trình duyệt không rõ · Hệ điều hành không rõ");
    }

    @Test
    @DisplayName("Firefox trên iPhone không bị gọi là Safari")
    void firefoxOnIphone() {
        UserAgentParser.ClientInfo info = UserAgentParser.parse(
                "Mozilla/5.0 (iPhone; CPU iPhone OS 17_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) FxiOS/124.0 Mobile/15E148 Safari/605.1.15");
        assertThat(info.browser()).isEqualTo("Firefox 124");
        assertThat(info.os()).isEqualTo("iOS");
        assertThat(info.device()).isEqualTo("Điện thoại");
    }
}
