package com.tinphatshopBe.chatservice.service;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.genai.Client;
import com.google.genai.types.GenerateContentResponse;
import com.tinphatshopBe.chatservice.dto.ContentGenerationRequest;
import com.tinphatshopBe.chatservice.dto.SeoGenerationRequest;
import com.tinphatshopBe.chatservice.entity.SeoGenerationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Service
@RequiredArgsConstructor
public class GeminiRequestSEOService {
    @Value("${gemini.api.key}")
    private String apiKey;
    @Value("${gemini.model2}")
    private String modelName;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private Client client;
    private void initializeClient() {
        if (client == null) {
            client = new Client.Builder().apiKey(apiKey).build();
        }
    }
    public Mono<SeoGenerationResponse> generateSeoAttributes(SeoGenerationRequest request) {
        return Mono.fromCallable(() -> {
            initializeClient();
            String prompt = buildSeoPrompt(request);

            try {
                GenerateContentResponse response = client.models.generateContent(modelName, prompt, null);
                String rawResponse = response.text();
                System.out.println("🤖 SEO Raw Response: " + rawResponse);
                return parseSeoResponse(rawResponse);
            } catch (Exception e) {
                System.err.println("❌ SEO Generation Error: " + e.getMessage());
                throw new RuntimeException("Failed to generate SEO data");
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }
    private String buildSeoPrompt(SeoGenerationRequest request) {
        return """
        Bạn là chuyên gia SEO & Copywriting hàng đầu cho sàn Thương mại điện tử (Shopee, Tiki) tại Việt Nam.
        Nhiệm vụ: Viết bộ thẻ SEO On-page (Title, Description, Keywords) để tăng tỷ lệ click (CTR) từ Google.
        
        THÔNG TIN SẢN PHẨM:
        - Tên: %s
        - Danh mục: %s
        - Thương hiệu: %s
        - Giá bán: %s VNĐ
        - Đặc điểm/Mô tả: %s
        
        YÊU CẦU TỐI ƯU HÓA (QUAN TRỌNG):
        
        1. SEO TITLE (Tiêu đề hiển thị Google):
           - Cấu trúc: [Tên sản phẩm chuẩn] + [Đặc điểm USP/Lợi ích lớn nhất] + [Tên Shop].
           - Độ dài: 50 - 65 ký tự (để không bị cắt bớt).
           - Phải hấp dẫn, ví dụ: "Giá rẻ vô địch", "Chính hãng", "Freeship".
        
        2. META DESCRIPTION (Mô tả hiển thị Google):
           - TUYỆT ĐỐI KHÔNG lặp lại y chang tiêu đề.
           - Viết theo văn phong tâm tình, giải quyết nỗi đau của khách hàng.
           - Cấu trúc bắt buộc: [Câu hỏi/Vấn đề] -> [Giải pháp từ sản phẩm] -> [Cam kết/Giá] -> [Kêu gọi hành động].
           - Độ dài: Tối thiểu 130 ký tự, Tối đa 158 ký tự.
           - Ví dụ mẫu: "Bạn lo răng ố vàng? Kem đánh răng P/S than hoạt tính giúp trắng răng sau 7 ngày. Hàng chính hãng, giá chỉ 25k tại TipaShop. Đặt hàng ngay!"
        
        3. LONG-TAIL KEYWORDS (Từ khóa đuôi dài):
           - Chỉ tạo ra đúng 6-8 từ khóa chất lượng nhất.
           - Độ dài: 4-7 từ/từ khóa.
           - Tập trung vào ý định mua hàng (VD: "mua kem đánh răng ps giá rẻ", "kem đánh răng ps 100g chính hãng").
        
        ĐỊNH DẠNG OUTPUT (JSON ONLY - KHÔNG GIẢI THÍCH THÊM):
        {
          "seoTitle": "...",
          "metaDescription": "...",
          "longTailKeywords": [
            "keyword 1",
            "keyword 2",
            ...
          ],
          "suggestion": "..."
        }
        """.formatted(
                request.getProductName(),
                request.getCategoryName(),
                request.getBrand() != null ? request.getBrand() : "TipaShop",
                request.getPrice(),
                request.getDescription() != null ? request.getDescription() : ""
        );
    }
    public Mono<String> generateProductDescription(ContentGenerationRequest request) {
        return Mono.fromCallable(() -> {
            initializeClient();

            String prompt = buildContentPrompt(request);

            try {
                GenerateContentResponse response = client.models.generateContent(modelName, prompt, null);
                String rawText = response.text();
                return cleanTextResponse(rawText);
            } catch (Exception e) {
                return "<p>Xin lỗi, không thể tạo nội dung lúc này. Lỗi: " + e.getMessage() + "</p>";
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }
    private String buildContentPrompt(ContentGenerationRequest request) {
        StringBuilder imageLinks = new StringBuilder();
        if (request.getImages() != null && !request.getImages().isEmpty()) {
            for (String img : request.getImages()) {
                imageLinks.append("- ").append(img).append("\n");
            }
        } else {
            imageLinks.append("(Không có ảnh - Hãy nhắc user liên hệ TipaShop để xem ảnh thật)\n");
        }

        return """
    Bạn là chuyên gia Content SEO của "TipaShop".
    Nhiệm vụ: Viết bài đánh giá sản phẩm (Review) chuẩn SEO, mang tính tư vấn, KHÔNG COPY văn mẫu.
    
    THÔNG TIN SẢN PHẨM:
    - Tên: %s
    - Thương hiệu: %s
    - Giá bán: %s
    - Đặc điểm: %s
    
    DANH SÁCH ẢNH (BẮT BUỘC DÙNG):
    %s
    
    YÊU CẦU VỀ GIAO DIỆN (STYLE MỚI - TINH TẾ HƠN):
    1. FONT CHỮ: Tuyệt đối KHÔNG set font-family (để web tự hiển thị font mặc định). KHÔNG dùng letter-spacing.
    2. TIÊU ĐỀ LỚN (H2, H3):
       - Font-size: 18px (Vừa phải, không quá to).
       - Margin: top 20px, bottom 10px.
       - Màu: Xanh Lá Đậm (#2e7d32).
    3. HÌNH ẢNH (QUAN TRỌNG):
       - Kích thước: Chỉ lấy 60%% chiều rộng (width: 60%%).
       - Căn giữa: margin: 20px auto.
       - Bo góc nhẹ: border-radius: 8px.
    4. KHUNG FAQ:
       - Màu nền: Xanh dương cực nhạt (#e3f2fd).
       - Viền: Xanh dương nhạt (#90caf9).
    
    CẤU TRÚC HTML TRẢ VỀ:
    
    <div>
       <!-- Tiêu đề chính -->
       <h2 style="color: #2e7d32; font-size: 19px; margin-top: 10px; margin-bottom: 10px; border-bottom: 2px solid #2e7d32; padding-bottom: 5px; line-height: 1.4;">Review [Tên sản phẩm] - Lựa chọn tiết kiệm từ TipaShop</h2>
       
       <!-- Intro -->
       <p style="font-style: italic; color: #555; line-height: 1.6; margin-bottom: 15px;">[Đoạn mở đầu: Nêu vấn đề và giải pháp từ sản phẩm].</p>
       
       <!-- Ảnh 1: Nhớ style width 60 -->
       [CHÈN ẢNH 1 VỚI STYLE: display: block; margin: 20px auto; width: 60%%; max-width: 60%%; height: auto; border-radius: 8px;]
       
       <!-- Mục 1 -->
       <h3 style="color: #2e7d32; font-size: 18px; font-weight: bold; margin-top: 20px; margin-bottom: 10px;">1. Tại sao nên mua tại TipaShop?</h3>
       <ul style="list-style: none; padding-left: 0; line-height: 1.6;">
           <li style="margin-bottom: 10px;">✅ <strong>[Lợi ích 1]:</strong> [Viết chi tiết].</li>
           <li style="margin-bottom: 10px;">✅ <strong>[Lợi ích 2]:</strong> [Viết chi tiết].</li>
           <li style="margin-bottom: 10px;">✅ <strong>Cam kết:</strong> Hàng chính hãng, date mới nhất.</li>
       </ul>
       
       <!-- Mục 2 -->
       <h3 style="color: #2e7d32; font-size: 18px; font-weight: bold; margin-top: 20px; margin-bottom: 10px;">2. Đặc điểm & Công dụng vượt trội</h3>
       <p style="line-height: 1.6;">[Mô tả công dụng thực tế, tập trung vào trải nghiệm người dùng].</p>
       
       <!-- Ảnh 2 -->
       [CHÈN ẢNH 2 VỚI STYLE: display: block; margin: 20px auto; width: 60%%; max-width: 60%%; height: auto; border-radius: 8px;]
       
       <!-- Mục 3: FAQ -->
       <h3 style="color: #0277bd; font-size: 18px; font-weight: bold; margin-top: 20px; margin-bottom: 10px;">3. Góc tư vấn & FAQ (Hỏi đáp)</h3>
       
       <div style="background-color: #e3f2fd; padding: 15px; border-radius: 8px; border: 1px solid #90caf9; line-height: 1.6;">
           <p style="margin-bottom: 8px;"><strong>Q: [Câu hỏi 1?]</strong></p>
           <p style="margin-bottom: 15px;">A: [Trả lời].</p>
           
           <p style="margin-bottom: 8px;"><strong>Q: [Câu hỏi 2?]</strong></p>
           <p style="margin-bottom: 15px;">A: [Trả lời].</p>
           
           <hr style="border-top: 1px dashed #90caf9; margin: 10px 0;">
           <p>💡 <strong>Mẹo nhỏ từ TipaShop:</strong> [Viết 1 mẹo hay].</p>
       </div>
       
       <!-- CTA -->
       <div style="text-align: center; margin-top: 30px; padding: 15px; background-color: #f1f8e9; border: 2px solid #2e7d32; border-radius: 8px;">
           <p style="font-size: 18px; color: #2e7d32; font-weight: bold; margin: 0;">🔥 Giá ưu đãi: %s - Chỉ có tại TipaShop 🔥</p>
           <p style="margin-top: 5px; color: #555; line-height: 1.6;">Bấm <strong>MUA NGAY</strong> để được giao hàng nhanh chóng!</p>
       </div>
    </div>
    """.formatted(
                request.getProductName(),
                request.getBrand(),
                request.getPrice(),
                request.getShortDescription(),
                imageLinks.toString(),
                request.getPrice()
        );
    }
    public Mono<String> generateShortDescription(ContentGenerationRequest request) {
        return Mono.fromCallable(() -> {
            initializeClient();

            String prompt = buildShortDescriptionPrompt(request);

            try {
                GenerateContentResponse response = client.models.generateContent(modelName, prompt, null);
                String rawText = response.text();
                return cleanTextResponse(rawText);
            } catch (Exception e) {
                return "<p>Thông tin đang cập nhật...</p>";
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    private String buildShortDescriptionPrompt(ContentGenerationRequest request) {
        return """
    Bạn là chuyên gia Copywriting cho trang sản phẩm Thương mại điện tử (Product Page).
    Nhiệm vụ: Viết đoạn "Mô tả ngắn" (Short Description) hiển thị ngay bên cạnh ảnh sản phẩm, dưới giá tiền.
    
    THÔNG TIN SẢN PHẨM:
    - Tên: %s
    - Thương hiệu: %s
    - Giá: %s
    - Đặc điểm: %s
    
    YÊU CẦU KỸ THUẬT & NỘI DUNG:
    1. MỤC ĐÍCH: Giúp khách hàng nắm bắt nhanh lợi ích cốt lõi (USP).
    2. ĐỘ DÀI: Cực ngắn (Khoảng 50-80 từ).
    3. STYLE (QUAN TRỌNG):
       - Tất cả chữ trong khung phải CÙNG MỘT CỠ (font-size: 14px).
       - Dòng chứa icon ✅ không được to hơn dòng tiêu đề.
    
    CẤU TRÚC MẪU (BẮT BUỘC TRẢ VỀ HTML THUẦN):
    
    <div class="product-short-summary" style="font-size: 14px; color: #333; line-height: 1.6;">
       <p style="margin-bottom: 8px; font-weight: 500;">[Câu tóm tắt 1 dòng: Vấn đề -> Giải pháp].</p>
       
       <ul style="list-style: none; padding-left: 0; margin-bottom: 10px;">
           <li style="margin-bottom: 5px; font-size: 14px;">✅ <strong>[Điểm nổi bật 1]:</strong> [Lợi ích ngắn gọn].</li>
           <li style="margin-bottom: 5px; font-size: 14px;">✅ <strong>[Điểm nổi bật 2]:</strong> [Lợi ích ngắn gọn].</li>
           <li style="margin-bottom: 5px; font-size: 14px;">✅ <strong>Cam kết:</strong> Chính hãng TipaShop & Date mới.</li>
       </ul>
       
       <!-- Anchor Link -->
       <a href="#product-details-content" 
          style="color: #0277bd; font-weight: 600; text-decoration: underline; font-size: 14px; cursor: pointer; display: block; margin-top: 5px;"
          onclick="document.getElementById('product-details-content').scrollIntoView({behavior: 'smooth'})">
          Xem đánh giá chi tiết & FAQ bên dưới 👇
       </a>
    </div>
    """.formatted(
                request.getProductName(),
                request.getBrand(),
                request.getPrice(),
                request.getShortDescription()
        );
    }
    public Mono<SeoGenerationResponse> generateBlogSeo(String title, String content) {
        return Mono.fromCallable(() -> {
            initializeClient();
            String cleanContent = content.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim();
            if (cleanContent.length() > 2000) cleanContent = cleanContent.substring(0, 2000);
            String prompt = """
            Bạn là chuyên gia SEO Content Marketing.
            Nhiệm vụ: Tạo Metadata chuẩn SEO cho bài viết Blog sau.
            
            TIÊU ĐỀ BÀI VIẾT: %s
            NỘI DUNG TÓM TẮT: %s
            
            YÊU CẦU:
            1. SEO Title: Hấp dẫn, chứa từ khóa chính, dưới 70 ký tự.
            2. Meta Description: Tóm tắt nội dung, kích thích click, dưới 160 ký tự.
            3. Keywords: 10 từ khóa liên quan (Long-tail keywords), mỗi từ 4-8 chữ.
            
            OUTPUT JSON:
            {
              "seoTitle": "...",
              "metaDescription": "...",
              "longTailKeywords": ["..."],
              "suggestion": "Lời khuyên ngắn gọn để bài viết tốt hơn"
            }
            """.formatted(title, cleanContent);
            GenerateContentResponse response = client.models.generateContent(modelName, prompt, null);
            return parseSeoResponse(response.text());
        }).subscribeOn(Schedulers.boundedElastic());
    }
    private SeoGenerationResponse parseSeoResponse(String rawResponse) {
        try {
            String jsonStr = extractJson(rawResponse);
            return objectMapper.readValue(jsonStr, SeoGenerationResponse.class);
        } catch (Exception e) {
            System.err.println("⚠️ JSON Parse Error for SEO: " + e.getMessage());
            return new SeoGenerationResponse();
        }
    }
    private String extractJson(String text) {
        text = text.trim();
        if (text.startsWith("```json")) {
            text = text.substring(7);
        } else if (text.startsWith("```")) {
            text = text.substring(3);
        }
        if (text.endsWith("```")) {
            text = text.substring(0, text.length() - 3);
        }

        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start >= 0 && end > start) {
            text = text.substring(start, end + 1);
        }
        return text.trim();
    }
    private String cleanTextResponse(String text) {
        if (text == null) return "";
        text = text.replaceAll("```html", "")
                .replaceAll("```", "")
                .trim();
        int firstDivIndex = text.indexOf("<div");
        if (firstDivIndex > 0) {
            text = text.substring(firstDivIndex);
        }
        int lastDivIndex = text.lastIndexOf("</div>");
        if (lastDivIndex > 0) {
            text = text.substring(0, lastDivIndex + 6);
        }
        return text.trim();
    }
}
