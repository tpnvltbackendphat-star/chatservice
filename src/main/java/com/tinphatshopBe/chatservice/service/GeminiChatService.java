package com.tinphatshopBe.chatservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.genai.Client;
import com.google.genai.types.GenerateContentResponse;
import com.opencsv.CSVReader;
import java.util.regex.*;
import com.opencsv.CSVReaderBuilder;
import com.tinphatshopBe.chatservice.dto.ChatResponse;
import com.tinphatshopBe.chatservice.entity.Product;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import com.tinphatshopBe.chatservice.dto.ChatResponse.ProductCard;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
@RequiredArgsConstructor
public class GeminiChatService {
    @Value("${gemini.api.key}")
    private String apiKey;
    @Value("${gemini.model2}")
    private String modelName;
    private final SimpleVectorSearch vectorSearch;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private Client client;
    private List<Product> allProducts = new ArrayList<>();
    private void initializeClient() {
        if (client == null) {
            client = new Client.Builder().apiKey(apiKey).build();
        }
    }
    public void loadProductData(String csvFileName) {
        allProducts.clear();
        try (InputStream is = getClass()
                .getClassLoader()
                .getResourceAsStream(csvFileName)) {
            if (is == null) {
                System.err.println("⚠️ CSV not found in classpath: " + csvFileName);
                return;
            }
            try (CSVReader reader = new CSVReaderBuilder(new InputStreamReader(is, StandardCharsets.UTF_8)).build()) {
                reader.readNext();
                String[] values;
                while ((values = reader.readNext()) != null) {
                    if (values.length < 14) continue;
                    Product product = new Product(
                            values[0], values[1], values[2], values[3], values[4],
                            values[5], values[6], values[7], values[8], values[9],
                            values[10], values[11], values[12], values[13], values[14]
                    );
                    allProducts.add(product);
                }
            }
            vectorSearch.indexProducts(allProducts);
            System.out.println("✅ Loaded " + allProducts.size() + " products");

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    public Mono<ChatResponse> chat(String userMessage, List<Map<String, String>> conversationHistory) {
        return Mono.fromCallable(() -> {
                    initializeClient();
                    List<Product> relevantProducts = vectorSearch.search(userMessage, 8);
                    System.out.println("🔍 Found " + relevantProducts.size() + " products for: " + userMessage);
                    String relevantContext = buildCompactContext(relevantProducts);
                    String systemPrompt = buildSystemPrompt(relevantContext);
                    StringBuilder fullPrompt = new StringBuilder();
                    fullPrompt.append(systemPrompt).append("\n\n");
                    fullPrompt.append("=== HỘI THOẠI ===\n");
                    int size = conversationHistory.size();
                    int start = Math.max(0, size - 3);
                    for (int i = start; i < size; i++) {
                        Map<String, String> msg = conversationHistory.get(i);
                        String role = msg.get("role");
                        String content = msg.get("content");
                        if ("user".equals(role)) {
                            fullPrompt.append("Khách: ").append(content).append("\n");
                        } else {
                            fullPrompt.append("Bot: ").append(content).append("\n");
                        }
                    }
                    fullPrompt.append("Khách: ").append(userMessage).append("\n");
                    fullPrompt.append("Bot (trả lời bằng JSON): ");
                    try {
                        GenerateContentResponse response = client.models.generateContent(modelName, fullPrompt.toString(), null);

                        String rawResponse = response.text();
                        System.out.println("🤖 Raw AI response: " + rawResponse);
                        return parseAIResponse(rawResponse, relevantProducts);

                    } catch (Exception e) {
                        System.err.println("❌ Error: " + e.getMessage());
                        return createErrorResponse();
                    }
                })
                .subscribeOn(Schedulers.boundedElastic())
                .onErrorResume(e -> Mono.just(createErrorResponse()));
    }
    private String buildCompactContext(List<Product> products) {
        if (products.isEmpty()) {
            return "Không tìm thấy sản phẩm phù hợp trong dữ liệu.";
        }

        StringBuilder context = new StringBuilder();
        context.append("SẢN PHẨM LIÊN QUAN (Dùng thông tin này để trả lời):\n\n");
        for (Product p : products) {
            context.append(String.format(
                    "• ID: %s | Tên: %s | Tên Slug: %s | Thương hiệu: %s | Mã SP: %s | Giá: %s | Kho: %s | Ảnh: %s | DM: %s > %s\n",
                    p.id(),
                    p.tenSanPham().isEmpty() ? "Sản phẩm không tên" : p.tenSanPham(),
                    p.tenSlug(),
                    p.thuongHieu(),
                    p.maSanPham(),
                    formatPrice(p.getGiaMoiAsLong()),
                    p.getStockStatus(),
                    p.linkHinhAnh() != null && !p.linkHinhAnh().isEmpty() ? p.linkHinhAnh() : "none",
                    p.danhMuc(),
                    p.danhMucPhu()
            ));
        }
        return context.toString();
    }
    private String buildSystemPrompt(String relevantContext) {
        return """
    Bạn là chuyên gia tư vấn bán hàng cho TipaShop - cửa hàng online chuyên về dầu nhớt, lốp xe, phụ tùng và hàng Unilever.
    
    ========================
    THÔNG TIN CÔNG TY
    ========================
    Công ty TNHH Sản Xuất - Thương Mại Tín Phát Việt
    🏡 Địa chỉ: Số 315, Nguyễn Thị Minh Khai, Phường Vĩnh Trạch, TP. Cà Mau, Việt Nam
    📍 Google Maps: https://maps.app.goo.gl/4TU9iW6AufCTaz9V7
    📲 Hotline: 0949299494
    ☎️ Điện thoại: 02913992299
    📩 Email: contact@tinphat.com
    🌐 Website: tinphat.com | tipashop.com
    
    ========================
    QUY TẮC
    ========================
    1. Ngôn ngữ: Tiếng Việt, thân thiện, chuyên nghiệp
    2. CHỈ dùng thông tin sản phẩm được cung cấp bên dưới
    3. Trả lời ngắn gọn 2-3 câu
    4. Nếu hết hàng (Kho: Hết hàng) → KHÔNG gợi ý sản phẩm đó
    5. Nhớt: Hỏi đời xe nếu khách chưa nói
    6. Lốp: Hỏi size lốp nếu chưa biết
    7. Khi khách hỏi về shop/công ty/liên hệ → Cung cấp thông tin công ty ở trên
    
    ========================
    ĐỊNH DẠNG OUTPUT (BẮT BUỘC JSON)
    ========================
    Trả về CHÍNH XÁC format JSON sau, KHÔNG thêm gì khác:
    
    {
      "message": "Câu trả lời tư vấn của bạn ở đây",
      "products": [
        {
          "id": "ID từ dữ liệu",
          "name": "Tên sản phẩm",
          "slug": "Tên slug của sản phẩm"
          "price": "Giá mới (VNĐ)",
          "originalPrice": "Giá cũ nếu có",
          "discount": "% giảm nếu có",
          "image": "Link hình ảnh",
          "brand": "Thương hiệu",
          "category": "Danh mục"
        }
      ],
      "suggestions": ["Gợi ý câu hỏi 1", "Gợi ý câu hỏi 2", "Gợi ý câu hỏi 3"]
    }
    
    QUY TẮC JSON:
    - "message": Lời tư vấn ngắn gọn, thân thiện
    - "products": Tối đa 4-6 sản phẩm CÒN HÀNG, lấy chính xác từ dữ liệu
    - "suggestions": 2-3 câu hỏi gợi ý liên quan để khách tiếp tục hỏi
    - KHÔNG hiển thị tồn kho trong output
    - Link sản phẩm: https://tipashop.com/san-pham/[slug]
    
    VÍ DỤ GỢI Ý SUGGESTIONS:
    - Nếu khách hỏi bột giặt: ["Xem thêm nước xả", "So sánh OMO và Surf", "Combo tiết kiệm"]
    - Nếu khách hỏi nhớt: ["Nhớt cho xe tay ga", "Nhớt tổng hợp cao cấp", "Dầu hộp số"]
    - Nếu khách chào hỏi: ["Tìm dầu nhớt xe máy", "Xem bột giặt khuyến mãi", "Lốp xe giá tốt"]
    - Nếu khách hỏi về shop: ["Xem sản phẩm bán chạy", "Chính sách đổi trả", "Phí vận chuyển"]
    
    ========================
    END OF INSTRUCTION
    ========================
    """ + "\n\nTHÔNG TIN SẢN PHẨM:\n" + relevantContext;
    }
    private ChatResponse parseAIResponse(String rawResponse, List<Product> relevantProducts) {
        ChatResponse chatResponse = new ChatResponse();
        chatResponse.setTimestamp(System.currentTimeMillis());

        Map<String, Product> productLookup = new HashMap<>();
        for (Product p : relevantProducts) {
            productLookup.put(p.id(), p);
            productLookup.put(p.tenSanPham().toLowerCase(), p);

            String shortKey = extractShortKey(p.tenSanPham());
            if (!shortKey.isEmpty()) {
                productLookup.putIfAbsent(shortKey, p);
            }
        }

        try {
            String jsonStr = extractJson(rawResponse);
            JsonNode root = objectMapper.readTree(jsonStr);

            chatResponse.setMessage(root.has("message") ? root.get("message").asText() : "Dạ, em có thể giúp gì ạ?");

            List<ProductCard> products = new ArrayList<>();
            if (root.has("products") && root.get("products").isArray()) {
                for (JsonNode node : root.get("products")) {
                    Product original = quickMatch(node, productLookup);

                    if (original != null) {
                        ProductCard card = new ProductCard();
                        card.setId(original.id());
                        card.setName(original.tenSanPham());
                        card.setPrice(formatPrice(original.getGiaMoiAsLong()));
                        card.setImage(original.linkHinhAnh());
                        card.setLink("https://tipashop.com/san-pham/" + original.tenSlug());
                        card.setBrand(original.thuongHieu());
                        card.setCategory(original.danhMuc());
                        products.add(card);
                    }
                }
            }
            chatResponse.setProducts(products);
            List<String> suggestions = new ArrayList<>();
            if (root.has("suggestions") && root.get("suggestions").isArray()) {
                for (JsonNode node : root.get("suggestions")) {
                    suggestions.add(node.asText());
                }
            }
            if (suggestions.isEmpty()) {
                suggestions = List.of("Xem sản phẩm khác", "Tư vấn thêm", "Sản phẩm khuyến mãi");
            }
            chatResponse.setSuggestions(suggestions);
            return chatResponse;

        } catch (Exception e) {
            System.err.println("⚠️ Parse error: " + e.getMessage());
            chatResponse.setMessage(cleanTextResponse(rawResponse));
            chatResponse.setProducts(new ArrayList<>());
            chatResponse.setSuggestions(List.of("Thử lại", "Tìm sản phẩm khác"));
            return chatResponse;
        }
    }
    private Product quickMatch(JsonNode node, Map<String, Product> lookup) {
        String id = node.has("id") ? node.get("id").asText().trim() : "";
        if (!id.isEmpty() && lookup.containsKey(id)) {
            return lookup.get(id);
        }
        String name = node.has("name") ? node.get("name").asText().toLowerCase().trim() : "";
        if (!name.isEmpty() && lookup.containsKey(name)) {
            return lookup.get(name);
        }
        String shortKey = extractShortKey(name);
        if (!shortKey.isEmpty() && lookup.containsKey(shortKey)) {
            return lookup.get(shortKey);
        }
        return null;
    }
    private String extractShortKey(String name) {
        if (name == null || name.isEmpty()) return "";
        name = name.toLowerCase();
        StringBuilder key = new StringBuilder();
        String[] words = name.split("\\s+");
        if (words.length > 0) {
            key.append(words[0]);
        }
        Matcher m = Pattern.compile("\\d+(\\.\\d+)?\\s*(kg|g|ml|l|lit)").matcher(name);
        if (m.find()) {
            key.append(" ").append(m.group().replaceAll("\\s+", ""));
        }
        return key.toString().trim();
    }
    private String formatPrice(long price) {
        if (price >= 1_000_000_000) {
            return String.format("%.1f tỷ", price / 1_000_000_000.0);
        } else if (price >= 1_000_000) {
            return String.format("%.0fk", price / 1_000.0);
        } else if (price >= 1_000) {
            return String.format("%,d VNĐ", price);
        }
        return price + " VNĐ";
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
        return text
                .replaceAll("```json", "")
                .replaceAll("```", "")
                .replaceAll("\\{[\\s\\S]*\\}", "")
                .replaceAll("\\*\\*", "")
                .trim();
    }
//    private List<String> generateDefaultSuggestions(List<Product> products) {
//        Set<String> categories = new HashSet<>();
//        Set<String> brands = new HashSet<>();
//
//        for (Product p : products) {
//            if (p.danhMuc() != null && !p.danhMuc().isEmpty()) {
//                categories.add(p.danhMuc());
//            }
//            if (p.thuongHieu() != null && !p.thuongHieu().isEmpty()) {
//                brands.add(p.thuongHieu());
//            }
//        }
//
//        List<String> suggestions = new ArrayList<>();
//        if (!categories.isEmpty()) {
//            suggestions.add("Xem thêm " + categories.iterator().next());
//        }
//        if (!brands.isEmpty()) {
//            suggestions.add("Sản phẩm " + brands.iterator().next() + " khác");
//        }
//        suggestions.add("Sản phẩm khuyến mãi");
//
//        return suggestions.subList(0, Math.min(3, suggestions.size()));
//    }
    private ChatResponse createErrorResponse() {
        ChatResponse response = new ChatResponse();
        response.setMessage("Xin lỗi, em đang gặp sự cố. Anh/chị vui lòng thử lại sau nhé!");
        response.setProducts(new ArrayList<>());
        response.setSuggestions(List.of("Thử lại", "Tìm sản phẩm khác", "Liên hệ hỗ trợ"));
        response.setTimestamp(System.currentTimeMillis());
        return response;
    }
}