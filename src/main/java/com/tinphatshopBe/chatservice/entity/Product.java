package com.tinphatshopBe.chatservice.entity;

public record Product(
        String id,
        String tenSanPham,
        String tenSlug,
        String moTa,
        String linkHinhAnh,
        String thuongHieu,
        String maSanPham,
        String giaMoi,
        String giaCu,
        String danhMuc,
        String danhMucPhu,
        String tonKho,
        String danhGia,
        String tyLeGiamGia,
        String canNang
) {
    public long getGiaMoiAsLong() {
        try {
            if (giaMoi == null || giaMoi.isEmpty()) return 0;
            if (giaMoi.contains("E") || giaMoi.contains("e")) {
                return Math.round(Double.parseDouble(giaMoi));
            }
            return Math.round(Double.parseDouble(giaMoi.replaceAll("[^0-9.]", "")));
        } catch (Exception e) {
            return 0;
        }
    }
    public int getTonKhoAsInt() {
        try {
            return Integer.parseInt(tonKho);
        } catch (Exception e) {
            return 0;
        }
    }
    public String getStockStatus() {
        int stock = getTonKhoAsInt();
        if (stock == 0) return "Hết hàng";
        if (stock < 1000) return "Còn " + stock;
        return "Còn hàng";
    }
}