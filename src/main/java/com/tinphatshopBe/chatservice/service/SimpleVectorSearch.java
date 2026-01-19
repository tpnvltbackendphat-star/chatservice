package com.tinphatshopBe.chatservice.service;

import com.tinphatshopBe.chatservice.entity.Product;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class SimpleVectorSearch {
    private List<ProductEmbedding> productEmbeddings = new ArrayList<>();
    static class ProductEmbedding {
        Product product;
        float[] embedding;
        String searchText;
        ProductEmbedding(Product product, float[] embedding, String searchText) {
            this.product = product;
            this.embedding = embedding;
            this.searchText = searchText;
        }
    }
    public void indexProducts(List<Product> products) {
        productEmbeddings.clear();

        for (Product product : products) {
            String rawText = buildRawSearchText(product);
            String normalizedText = removeAccents(rawText).toLowerCase();

            float[] embedding = createSimpleEmbedding(normalizedText);
            productEmbeddings.add(new ProductEmbedding(product, embedding, normalizedText));
        }
        System.out.println("✅ Indexed " + productEmbeddings.size() + " products with full-text search capability.");
    }
    public List<Product> search(String query, int topN) {
        if (productEmbeddings.isEmpty()) return Collections.emptyList();

        String normalizedQuery = removeAccents(query).toLowerCase().trim();
        float[] queryEmbedding = createSimpleEmbedding(normalizedQuery);
        List<ScoredProduct> scored = new ArrayList<>();
        String[] queryKeywords = normalizedQuery.split("\\s+");
        for (ProductEmbedding pe : productEmbeddings) {
            float similarity = cosineSimilarity(queryEmbedding, pe.embedding);
            if (pe.searchText.contains(normalizedQuery)) {
                similarity += 0.5f;
            } else {
                int matchCount = 0;
                for(String kw : queryKeywords) {
                    if(pe.searchText.contains(kw)) matchCount++;
                }
                if(matchCount > 0) similarity += (0.1f * matchCount);
            }
            scored.add(new ScoredProduct(pe.product, similarity));
        }
        return scored.stream()
                .sorted((a, b) -> Float.compare(b.score, a.score))
                .limit(topN)
                .map(sp -> sp.product)
                .collect(Collectors.toList());
    }
    static class ScoredProduct {
        Product product;
        float score;
        ScoredProduct(Product product, float score) { this.product = product; this.score = score; }
    }
    private String buildRawSearchText(Product product) {
        StringBuilder text = new StringBuilder();

        text.append(product.tenSanPham()).append(" ");
        text.append(product.moTa()).append(" ");
        text.append(product.thuongHieu()).append(" ");
        text.append(product.maSanPham()).append(" ");
        text.append(product.danhMuc()).append(" ");
        text.append(product.danhMucPhu()).append(" ");
        text.append(product.canNang()).append(" ");

        return text.toString()
                .replaceAll("\\s+", " ")
                .trim();
    }
    private float[] createSimpleEmbedding(String text) {
        float[] embedding = new float[300];
        if (text.isEmpty()) return embedding;

        for (int i = 0; i < Math.min(text.length(), 100); i++) {
            embedding[i] = (float) text.charAt(i) / 255.0f;
        }

        String[] words = text.split("\\s+");
        for (int i = 0; i < Math.min(words.length, 100); i++) {
            int dim = 100 + (Math.abs(words[i].hashCode()) % 100);
            embedding[dim] += 1.0f;
        }

        for (int i = 0; i < text.length() - 1; i++) {
            int dim = 200 + (Math.abs(text.substring(i, i + 2).hashCode()) % 100);
            embedding[dim] += 0.5f;
        }
        float norm = 0;
        for (float v : embedding) norm += v * v;
        norm = (float) Math.sqrt(norm);
        if (norm > 0) {
            for (int i = 0; i < embedding.length; i++) embedding[i] /= norm;
        }
        return embedding;
    }
    private float cosineSimilarity(float[] a, float[] b) {
        float dot = 0.0f;
        for (int i = 0; i < a.length; i++) dot += a[i] * b[i];
        return dot;
    }
    public static String removeAccents(String text) {
        if (text == null) return "";
        String temp = Normalizer.normalize(text, Normalizer.Form.NFD);
        Pattern pattern = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
        return pattern.matcher(temp).replaceAll("").replaceAll("đ", "d").replaceAll("Đ", "D");
    }
}