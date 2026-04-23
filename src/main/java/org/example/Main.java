package org.example;
import com.microsoft.playwright.*;
import com.microsoft.playwright.options.WaitUntilState;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

//TIP To <b>Run</b> code, press <shortcut actionId="Run"/> or
// click the <icon src="AllIcons.Actions.Execute"/> icon in the gutter.
public class Main {
    public static void main(String[] args) {
        // Cấu hình tên file lưu trữ
        String outputFileName = "grab_menu.html";
        String targetUrl = "https://food.grab.com/vn/vi/restaurant/bami-bread-b%C3%A1nh-m%C3%AC-h%E1%BB%99i-an-tr%E1%BA%A7n-h%C6%B0ng-%C4%91%E1%BA%A1o-delivery/VNGFVN00000819?"; // Thay bằng link GrabFood/ShopeeFood của bạn

        try (Playwright playwright = Playwright.create()) {
            // 1. Khởi tạo trình duyệt (Thêm User-Agent để giống người dùng thật hơn)
            Browser browser = playwright.chromium().launch(new BrowserType.LaunchOptions()
                    .setHeadless(true));

            BrowserContext context = browser.newContext(new Browser.NewContextOptions()
                    .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"));

            Page page = context.newPage();

            System.out.println("Đang tải trang: " + targetUrl);

            // 2. Mở trang và chờ đến khi mạng rảnh rỗi (JS đã render xong data)
            // Lưu ý: Sửa lỗi cú pháp WaitUntilState
            page.navigate(targetUrl, new Page.NavigateOptions()
                    .setWaitUntil(WaitUntilState.NETWORKIDLE));

            // 3. Lấy toàn bộ mã nguồn HTML sau khi đã render
            String renderedHtml = page.content();

            // 4. Ghi nội dung ra file với định dạng UTF-8
            Path path = Paths.get(outputFileName);
            Files.writeString(path, renderedHtml, StandardCharsets.UTF_8);

            System.out.println("Đã lưu dữ liệu thành công vào file: " + path.toAbsolutePath());

        } catch (Exception e) {
            System.err.println("Có lỗi xảy ra trong quá trình lưu file: " + e.getMessage());
            e.printStackTrace();
        }

        File input = new File("grab_menu.html");

        try {
            // 2. Dùng Jsoup đọc trực tiếp từ File. Bắt buộc phải thêm "UTF-8" để không lỗi font tiếng Việt.
            Document doc = Jsoup.parse(input, "UTF-8");

            // 3. Tìm tất cả các thẻ script
            Elements scripts = doc.select("script");
            String jsonString = null;

            // 4. Lọc ra thẻ script chứa dữ liệu MenuItem
            for (Element script : scripts) {
                if (script.html().contains("\"@type\":\"MenuItem\"")) {
                    jsonString = script.html();
                    break;
                }
            }

            if (jsonString == null) {
                System.out.println("Không tìm thấy thẻ script chứa menu trong file này!");
                return;
            }

            // 5. Dùng Jackson ObjectMapper để đọc chuỗi JSON
            ObjectMapper mapper = new ObjectMapper();

            // Chỉ cắt tiền tố rác nếu ký tự đầu tiên chưa phải JSON hợp lệ.
            String trimmedJson = jsonString.trim();
            if (!trimmedJson.startsWith("{") && !trimmedJson.startsWith("[")) {
                int objectStart = trimmedJson.indexOf('{');
                int arrayStart = trimmedJson.indexOf('[');
                int startIndex;
                if (objectStart == -1) {
                    startIndex = arrayStart;
                } else if (arrayStart == -1) {
                    startIndex = objectStart;
                } else {
                    startIndex = Math.min(objectStart, arrayStart);
                }

                if (startIndex != -1) {
                    trimmedJson = trimmedJson.substring(startIndex);
                }
            }

            JsonNode rootNode = mapper.readTree(trimmedJson);

            System.out.println("Bắt đầu bóc tách từ file HTML:\n");
            System.out.println("--------------------------------------------------");

            // 6. Lặp qua cấu trúc JSON và lấy dữ liệu
            int extractedCount = 0;

            // Grab thường trả schema object với hasMenu -> hasMenuSection -> hasMenuItem
            JsonNode sectionsNode = rootNode.path("hasMenu").path("hasMenuSection");
            if (sectionsNode.isArray()) {
                for (JsonNode sectionNode : sectionsNode) {
                    String sectionName = sectionNode.path("name").asText("Không rõ nhóm");
                    JsonNode itemsNode = sectionNode.path("hasMenuItem");
                    if (!itemsNode.isArray()) {
                        continue;
                    }

                    for (JsonNode itemNode : itemsNode) {
                        if (!"MenuItem".equals(itemNode.path("@type").asText())) {
                            continue;
                        }

                        String name = itemNode.path("name").asText("N/A");
                        String description = itemNode.path("description").asText("");
                        JsonNode offersNode = itemNode.path("offers");
                        String price = offersNode.path("price").asText("N/A");
                        String currency = offersNode.path("priceCurrency").asText("");

                        System.out.println("Nhóm    : " + sectionName);
                        System.out.println("Tên món : " + name);
                        System.out.println("Giá tiền: " + price + " " + currency);
                        System.out.println("Mô tả   : " + description);
                        System.out.println("--------------------------------------------------");
                        extractedCount++;
                    }
                }
            } else if (rootNode.isArray()) {
                // Fallback cho nguồn dữ liệu cũ dạng array phẳng
                for (JsonNode itemNode : rootNode) {
                    if (!"MenuItem".equals(itemNode.path("@type").asText())) {
                        continue;
                    }

                    String name = itemNode.path("name").asText("N/A");
                    String description = itemNode.path("description").asText("");
                    JsonNode offersNode = itemNode.path("offers");
                    String price = offersNode.path("price").asText("N/A");
                    String currency = offersNode.path("priceCurrency").asText("");

                    System.out.println("Tên món : " + name);
                    System.out.println("Giá tiền: " + price + " " + currency);
                    System.out.println("Mô tả   : " + description);
                    System.out.println("--------------------------------------------------");
                    extractedCount++;
                }
            }

            if (extractedCount == 0) {
                System.out.println("Không trích xuất được món nào. Có thể cấu trúc JSON đã thay đổi.");
            } else {
                System.out.println("Tổng số món đã bóc tách: " + extractedCount);
            }

        } catch (IOException e) {
            System.err.println("Lỗi khi đọc file HTML: " + e.getMessage());
            System.err.println("Hãy chắc chắn file '" + input.getName() + "' tồn tại đúng đường dẫn.");
        } catch (Exception e) {
            System.err.println("Lỗi bóc tách JSON: " + e.getMessage());
            e.printStackTrace();
        }
    }
}