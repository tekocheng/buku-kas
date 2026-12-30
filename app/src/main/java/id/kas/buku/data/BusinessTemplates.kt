package id.kas.buku.data

data class TemplateItem(
    val name: String,
    val category: String,
    val priceRupiah: Long,
)

data class BusinessTemplate(
    val id: String,
    val label: String,
    val items: List<TemplateItem>,
)

object BusinessTemplates {
    val DEFAULT_UMUM = BusinessTemplate(
        id = "umum",
        label = "Umum / Jasa",
        items = listOf(
            TemplateItem("Jasa Standar", "Jasa", 25_000),
            TemplateItem("Jasa Prioritas", "Jasa", 50_000),
            TemplateItem("Produk Reguler", "Produk", 15_000),
            TemplateItem("Paket Hemat", "Paket", 35_000),
        ),
    )

    val ALL: List<BusinessTemplate> = listOf(
        DEFAULT_UMUM,
        BusinessTemplate(
            id = "carwash",
            label = "Cuci Kendaraan",
            items = listOf(
                TemplateItem("Cuci Motor", "Motor", 15_000),
                TemplateItem("Cuci Motor Besar", "Motor", 20_000),
                TemplateItem("Cuci Mobil Kecil", "Mobil", 40_000),
                TemplateItem("Cuci Mobil Besar", "Mobil", 50_000),
                TemplateItem("Vakum Interior", "Mobil", 25_000),
                TemplateItem("Cuci + Wax Motor", "Paket", 30_000),
            ),
        ),
        BusinessTemplate(
            id = "laundry",
            label = "Laundry",
            items = listOf(
                TemplateItem("Cuci Kering", "Kiloan", 7_000),
                TemplateItem("Cuci Setrika", "Kiloan", 10_000),
                TemplateItem("Setrika Saja", "Kiloan", 6_000),
                TemplateItem("Express 1 Hari", "Paket", 18_000),
                TemplateItem("Cuci Selimut", "Satuan", 25_000),
                TemplateItem("Cuci Sepatu", "Satuan", 30_000),
            ),
        ),
        BusinessTemplate(
            id = "bengkel",
            label = "Bengkel",
            items = listOf(
                TemplateItem("Servis Ringan", "Servis", 45_000),
                TemplateItem("Ganti Oli", "Servis", 20_000),
                TemplateItem("Tambal Ban", "Ban", 15_000),
                TemplateItem("Tune Up", "Paket", 85_000),
                TemplateItem("Ganti Kampas Rem", "Servis", 30_000),
                TemplateItem("Busi / Sparepart", "Produk", 25_000),
            ),
        ),
        BusinessTemplate(
            id = "barbershop",
            label = "Barbershop",
            items = listOf(
                TemplateItem("Potong Rambut", "Dewasa", 35_000),
                TemplateItem("Potong + Cuci", "Paket", 45_000),
                TemplateItem("Cukur Jenggot", "Tambahan", 15_000),
                TemplateItem("Potong Anak", "Anak", 25_000),
                TemplateItem("Pomade / Wax", "Produk", 50_000),
            ),
        ),
        BusinessTemplate(
            id = "kedai",
            label = "Kedai / Minuman",
            items = listOf(
                TemplateItem("Kopi Susu", "Minuman", 18_000),
                TemplateItem("Es Teh Manis", "Minuman", 8_000),
                TemplateItem("Americano", "Minuman", 15_000),
                TemplateItem("Nasi Goreng", "Makanan", 22_000),
                TemplateItem("Mie Goreng", "Makanan", 18_000),
                TemplateItem("Snack Ringan", "Camilan", 12_000),
            ),
        ),
        BusinessTemplate(
            id = "atk",
            label = "Toko ATK & Fotokopi",
            items = listOf(
                TemplateItem("Fotokopi HVS", "Cetak", 500),
                TemplateItem("Print Hitam Putih", "Cetak", 1_000),
                TemplateItem("Print Warna", "Cetak", 2_500),
                TemplateItem("Jilid Spiral", "Jasa", 10_000),
                TemplateItem("Laminating A4", "Jasa", 5_000),
                TemplateItem("Pulpen Standar", "ATK", 4_000),
                TemplateItem("Buku Tulis", "ATK", 6_000),
                TemplateItem("Materai 10.000", "ATK", 12_000),
            ),
        ),
        BusinessTemplate(
            id = "warung",
            label = "Warung / Sembako",
            items = listOf(
                TemplateItem("Beras 1 Kg", "Pokok", 16_000),
                TemplateItem("Minyak Goreng 1 L", "Pokok", 18_000),
                TemplateItem("Gula Pasir 1 Kg", "Pokok", 18_000),
                TemplateItem("Mie Instan", "Makanan", 4_000),
                TemplateItem("Air Galon Isi Ulang", "Minuman", 7_000),
                TemplateItem("Gas LPG 3 Kg", "Pokok", 22_000),
            ),
        ),
        BusinessTemplate(
            id = "konter",
            label = "Konter / Aksesoris HP",
            items = listOf(
                TemplateItem("Pulsa 10.000", "Pulsa", 12_000),
                TemplateItem("Pulsa 25.000", "Pulsa", 27_000),
                TemplateItem("Paket Data", "Pulsa", 35_000),
                TemplateItem("Tempered Glass", "Aksesoris", 25_000),
                TemplateItem("Kabel Charger", "Aksesoris", 30_000),
                TemplateItem("Servis Ringan HP", "Servis", 50_000),
            ),
        ),
    )

    fun toEntities(template: BusinessTemplate): List<ServiceEntity> =
        template.items.mapIndexed { idx, item ->
            ServiceEntity(
                name = item.name,
                category = item.category,
                priceRupiah = item.priceRupiah,
                active = true,
                sortOrder = idx + 1,
            )
        }
}
