package vn.jarvis.aiengine

const val GB = 1_000_000_000L
fun Health.checkBudget(gb: Int, weights: Long, image: Boolean) {
    require(gb in 1..20 && weights > 0) { "Chọn đủ tệp mô hình" }
    val estimate = weights + if (image) 2 * GB else 768L shl 20
    val need = "%.1f".format(estimate.toDouble()/GB)
    check(estimate <= gb*GB) { "Cần khoảng $need GB, vượt mức $gb GB. Hãy chọn bản nén nhỏ hơn." }
    check(estimate < available) { "Cần khoảng $need GB, RAM trống %.1f GB. Đóng bớt ứng dụng hoặc chọn bản nhỏ hơn.".format(available.toDouble()/GB) }
    check(thermal < 4) { "Máy quá nóng. Hãy để máy nguội." }
}
