# Play It – Android Native Background Audio Player & Ad Shield

Ứng dụng Android Native nghe nhạc YouTube và âm thanh trong nền hiện đại, tích hợp công nghệ chặn quảng cáo **Ad Shield**, điều khiển thông báo chuẩn **MediaSession / Material You MediaStyle** cao cấp.

## 🌟 Tính Năng Cốt Lõi

1. **Background Playback (Phát nhạc nền):**
   - Tiếp tục phát nhạc khi chuyển ứng dụng hoặc tắt màn hình điện thoại.
   - Hoạt động ổn định nhờ AndroidX `MediaSessionService` và `foregroundServiceType="mediaPlayback"`.
   - Giữ kết nối âm thanh liên tục qua chế độ `WAKE_MODE_LOCAL`.

2. **Giao Diện Thanh Thông Báo (Notification) Siêu Xịn:**
   - Chuẩn Android 13/14/15 `MediaStyleNotificationHelper` kết hợp Material You.
   - Hiển thị ảnh bìa Album sắc nét với độ phân giải cao (`LargeIcon`).
   - Tự động đổi màu nền thông báo hài hòa theo sắc độ của ảnh bìa bài hát.
   - Thanh tiến trình sóng âm (Waveform seekbar) trực tiếp trên Notification Shade và Màn hình khóa (Lock Screen).
   - Bộ 3 nút điều khiển tối ưu: `[Previous]` `[Play / Pause]` `[Next]`.
   - Hỗ trợ đầy đủ phím bấm tai nghe và Bluetooth Headset.

3. **Khiên Chặn Quảng Cáo (Ad Shield):**
   - Tự động nhận diện và chặn đứng các yêu cầu quảng cáo video, banner và tracker (`googleads`, `doubleclick`, `pagead`, v.v.).
   - Loại bỏ gián đoạn giữa chừng khi đang nghe nhạc.
   - Hiển thị huy hiệu trạng thái Ad Shield và bộ đếm số lượng quảng cáo đã chặn trực tiếp trên giao diện.

4. **Tích Hợp YouTube Mượt Mà:**
   - Dán liên kết YouTube bất kỳ (`https://youtu.be/...` hoặc `watch?v=...`) để phát trong nền ngay lập tức.
   - Tự động lấy tiêu đề, tác giả và thumbnail chuẩn HD không cần API Key phức tạp.
   - Đề xuất sẵn các kênh nhạc YouTube chất lượng cao (Lofi Girl, Chill beats, Synthwave).

5. **Xử Lý Âm Thanh Thông Minh (Smart Audio):**
   - **Audio Focus:** Tự động giảm âm lượng (ducking) khi có chuông thông báo, tạm dừng khi có cuộc gọi đến và tự phát lại khi ngắt máy.
   - **Headphone Disconnect:** Tự động tạm dừng tức thì khi rút tai nghe hoặc ngắt Bluetooth (`ACTION_AUDIO_BECOMING_NOISY`).
   - **Hẹn giờ tắt nhạc (Sleep Timer):** 15, 30, 45, 60 phút, tự động giảm dần âm lượng (fading) trong 60 giây cuối trước khi tắt.
   - **Tùy chỉnh tốc độ:** 0.5x, 0.75x, 1.0x, 1.25x, 1.5x, 2.0x.

6. **Giao Diện Jetpack Compose & Material 3:**
   - Thiết kế Dark-first tối giản, sang trọng, tập trung thao tác thuận tiện bằng một tay.
   - MiniPlayer ghim nổi mượt mà phía trên thanh điều hướng dưới.
