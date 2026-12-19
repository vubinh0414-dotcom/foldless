# Foldless

Một "folder" app cho màn hình ngoài Samsung Z Flip: lưới app vuốt ngang (gồm cả work profile) để mở những app mà launcher Samsung trên màn hình ngoài không cho mở (Play Store, Files, Zalo, YouTube, app work profile...). Vẫn dùng launcher mặc định của Samsung bình thường, Foldless chỉ là một app để mở từ đó.

Tính năng: icon tròn, thanh trạng thái tự vẽ ngang hàng camera, hình nền riêng, ẩn app (chọn nhiều), tạo folder (chọn nhiều hoặc kéo thả app đè lên nhau).

## 1. Build APK

1. Đẩy toàn bộ thư mục này lên nhánh `main` của repo GitHub (nhớ cả file `app/foldless.keystore`).
2. Tab Actions, workflow **Build Foldless APK** tự chạy (hoặc Run workflow).
3. Tải artifact `Foldless-debug`, giải nén ra `app-debug.apk`, cài lên máy.

## 2. Cập nhật app mà không phải gỡ bản cũ

Android chỉ cho cài đè khi bản mới ký cùng khóa với bản đang cài. Trước đây GitHub Actions ký bằng khóa debug tự sinh mỗi lần một khác nên không cài đè được. Từ bản này dự án có khóa ký cố định `app/foldless.keystore`, mọi bản build đều dùng khóa đó, và `versionCode` tăng theo số lần chạy workflow.

- **Lần đầu chuyển sang bản này phải gỡ bản cũ một lần** (mất cài đặt ẩn app, folder, hình nền). Từ bản sau cài đè thoải mái.
- Đừng xóa hoặc đổi `app/foldless.keystore`, nếu không lại phải gỡ app. Khóa này chỉ dùng cho app của mày, để trong repo riêng tư.

## 3. Dùng trên màn hình ngoài

Samsung chặn app tự mở app khác trên màn hình ngoài bằng popup "Mở điện thoại để tiếp tục". Lệnh `am start --display N` chạy bằng quyền shell thì không bị chặn, nên Foldless mở app bằng lệnh đó qua Shizuku:

1. Cài Shizuku, bật Developer options, Gỡ lỗi không dây, khởi động Shizuku trong app Shizuku (ghép cặp không dây, không cần máy tính).
2. Mở "Foldless - Cài đặt" ở màn hình trong, bấm "Cấp quyền Shizuku".
3. Bấm app trong Foldless trên màn hình ngoài: app mở bằng `am start`, app work profile thêm `--user N`.

Lưu ý:
- Shizuku dừng khi tắt Developer options và sau mỗi lần khởi động lại máy (đã thử), nên phải bật lại.
- Không có Shizuku thì Foldless dùng đường cũ, Samsung có thể hiện popup chặn.
- App ngân hàng hay chặn khi bật Developer options. Chuyển app ngân hàng sang máy khác nếu cần.

## 4. Cách dùng

- **Nhấn giữ app**: menu Chọn nhiều, Ẩn app này, Thông tin ứng dụng.
- **Nhấn giữ rồi kéo** app thả lên app khác: tạo folder tên "Folder". Thả lên folder: thêm app vào folder. Kéo tới mép trái hoặc phải màn hình để lật trang.
- **Chọn nhiều** (menu ⋮ ở góc dưới phải, hoặc từ menu nhấn giữ): bấm các app rồi chọn Ẩn hoặc Tạo folder. Nhập tên folder có sẵn thì thêm vào folder đó.
- **Nhấn giữ folder**: đổi tên, xóa folder. Mở folder rồi nhấn giữ app để bỏ khỏi folder.
- **App đã ẩn**: menu ⋮, "App đã ẩn", chọn app rồi bấm "Hiện lại".
- **Hình nền**: menu ⋮, "Cài đặt, hình nền" (nên làm ở màn hình trong).

## 5. Giới hạn cần biết

- Chỉ đọc được work profile Android thật (Android Enterprise, Island, Shelter...). Secure Folder của Samsung là user riêng nên launcher bên thứ ba không liệt kê được.
- Work mode đang tắt thì app work không hiện hoặc không mở được. Bật work mode rồi Foldless tự cập nhật.
- App không hỗ trợ resize có thể méo hoặc crash trên màn hình ngoài.
- Kéo thả chỉ thả được lên app hoặc folder đang hiện trên màn hình. Lật trang bằng cách giữ app ở mép.
- Thanh trạng thái tự tính vị trí theo display cutout, nếu camera nằm sai chỗ thì sửa `StatusStrip.applyCutout`.
