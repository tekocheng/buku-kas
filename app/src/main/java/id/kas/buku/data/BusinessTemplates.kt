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
        BusinessTemplate(
            id = "kuliner_po",
            label = "Kuliner Rumahan / PO",
            items = listOf(
                TemplateItem("Dimsum Isi 6", "PO", 20_000),
                TemplateItem("Frozen Nugget", "Frozen", 35_000),
                TemplateItem("Ayam Marinasi 500g", "Frozen", 40_000),
                TemplateItem("Nasi Box Standar", "Katering", 25_000),
                TemplateItem("Katering Harian", "Katering", 30_000),
                TemplateItem("Sambal Botol", "Produk", 22_000),
            ),
        ),
        BusinessTemplate(
            id = "warteg",
            label = "Warung Makan / Warteg",
            items = listOf(
                TemplateItem("Nasi + 1 Lauk", "Makanan", 12_000),
                TemplateItem("Nasi + 2 Lauk", "Makanan", 16_000),
                TemplateItem("Nasi Telur Dadar", "Makanan", 10_000),
                TemplateItem("Gorengan (3 pcs)", "Camilan", 5_000),
                TemplateItem("Es Teh Manis", "Minuman", 4_000),
                TemplateItem("Air Mineral", "Minuman", 4_000),
            ),
        ),
        BusinessTemplate(
            id = "cuci_sepatu",
            label = "Cuci Sepatu & Tas",
            items = listOf(
                TemplateItem("Fast Clean Sepatu", "Sepatu", 25_000),
                TemplateItem("Deep Clean Sepatu", "Sepatu", 40_000),
                TemplateItem("Unyellowing Midsole", "Perawatan", 50_000),
                TemplateItem("Cuci Tas Kecil", "Tas", 30_000),
                TemplateItem("Cuci Tas Besar", "Tas", 45_000),
                TemplateItem("Reparasi Ringan", "Perawatan", 35_000),
            ),
        ),
        BusinessTemplate(
            id = "jastip",
            label = "Jastip & Reseller",
            items = listOf(
                TemplateItem("Fee Jastip Kecil", "Jasa", 10_000),
                TemplateItem("Fee Jastip Besar", "Jasa", 25_000),
                TemplateItem("Produk Reguler", "Produk", 50_000),
                TemplateItem("Paket Bundling", "Paket", 95_000),
                TemplateItem("Ongkir Lokal", "Antar", 10_000),
            ),
        ),
        BusinessTemplate(
            id = "jahit",
            label = "Jahit & Permak Pakaian",
            items = listOf(
                TemplateItem("Potong Celana", "Permak", 15_000),
                TemplateItem("Kecilkan Baju", "Permak", 25_000),
                TemplateItem("Ganti Resleting", "Permak", 20_000),
                TemplateItem("Obras / Tambal", "Permak", 10_000),
                TemplateItem("Jahit Kemeja", "Jahit", 120_000),
                TemplateItem("Jahit Gamis / Dress", "Jahit", 150_000),
            ),
        ),
        BusinessTemplate(
            id = "salon",
            label = "Salon / Kecantikan",
            items = listOf(
                TemplateItem("Potong Rambut", "Rambut", 40_000),
                TemplateItem("Cuci + Blow", "Rambut", 35_000),
                TemplateItem("Creambath", "Perawatan", 65_000),
                TemplateItem("Catok / Styling", "Rambut", 45_000),
                TemplateItem("Manicure", "Kuku", 55_000),
                TemplateItem("Pedicure", "Kuku", 60_000),
            ),
        ),
        BusinessTemplate(
            id = "depot_air",
            label = "Depot Air & Gas LPG",
            items = listOf(
                TemplateItem("Isi Ulang Mineral", "Air", 6_000),
                TemplateItem("Isi Ulang RO", "Air", 8_000),
                TemplateItem("Galon Baru + Isi", "Air", 45_000),
                TemplateItem("Gas LPG 3 Kg", "Gas", 22_000),
                TemplateItem("Gas LPG 12 Kg", "Gas", 195_000),
                TemplateItem("Jasa Antar", "Antar", 3_000),
            ),
        ),
        BusinessTemplate(
            id = "bangunan",
            label = "Toko Bangunan Kecil",
            items = listOf(
                TemplateItem("Semen 1 Sak", "Material", 65_000),
                TemplateItem("Cat Tembok 1 Kg", "Cat", 35_000),
                TemplateItem("Paku 1 Kg", "Alat", 22_000),
                TemplateItem("Pipa PVC 3/4", "Pipa", 28_000),
                TemplateItem("Kuas / Roller", "Alat", 18_000),
                TemplateItem("Lem / Sealant", "Alat", 30_000),
            ),
        ),
        BusinessTemplate(
            id = "petshop",
            label = "Pet Shop & Grooming",
            items = listOf(
                TemplateItem("Mandi Kucing", "Grooming", 55_000),
                TemplateItem("Grooming Jamur", "Grooming", 75_000),
                TemplateItem("Mandi Anjing Kecil", "Grooming", 70_000),
                TemplateItem("Pakan Kucing 500g", "Pakan", 25_000),
                TemplateItem("Pasir Kucing 5 L", "Kebutuhan", 35_000),
                TemplateItem("Vitamin / Obat", "Perawatan", 30_000),
            ),
        ),
        BusinessTemplate(
            id = "rental",
            label = "Rental & Sewa Barang",
            items = listOf(
                TemplateItem("Sewa Harian Kecil", "Sewa", 30_000),
                TemplateItem("Sewa Harian Besar", "Sewa", 75_000),
                TemplateItem("Paket Weekend", "Paket", 130_000),
                TemplateItem("Tambahan Jam", "Sewa", 10_000),
                TemplateItem("Jasa Antar Jemput", "Antar", 20_000),
            ),
        ),
        BusinessTemplate(
            id = "gerobak",
            label = "Gerobak / Jajanan",
            items = listOf(
                TemplateItem("Porsi Reguler", "Makanan", 10_000),
                TemplateItem("Porsi Jumbo", "Makanan", 15_000),
                TemplateItem("Topping Ekstra", "Tambahan", 3_000),
                TemplateItem("Paket Hemat", "Paket", 18_000),
                TemplateItem("Minuman Cup", "Minuman", 6_000),
                TemplateItem("Air Mineral", "Minuman", 4_000),
            ),
        ),
    )

    fun filter(query: String): List<BusinessTemplate> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return ALL
        return ALL.filter { tpl ->
            tpl.label.lowercase().contains(q) || tpl.items.any { it.name.lowercase().contains(q) }
        }
    }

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
