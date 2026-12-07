import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Scanner;

/** Entry point: menu berulang. Input tidak valid tidak membuat program berhenti. */
public class RencanakuApp {
    private static final Path FILE_FAKTA = Planner.FILE_FAKTA;

    private final Planner planner = new Planner(LocalDate.now());
    private final Scanner in = new Scanner(System.in);

    public static void main(String[] args) {
        new RencanakuApp().menu();
    }

    void menu() {
        boolean jalan = true;
        while (jalan) {
            System.out.println("\n=== RENCANAKU ===");
            System.out.println("1 Tambah tugas        2 Tambah jadwal tetap   3 Catat energi");
            System.out.println("4 Tandai selesai      5 Lihat prioritas       6 Ekspor fakta ke Prolog");
            System.out.println("7 Lihat slot kosong   8 Muat data contoh      9 Lihat semua aktivitas");
            System.out.println("10 Hapus tugas        11 Hapus jadwal");
            System.out.println("0 Keluar");
            Integer pilihan = bacaAngka("Pilih menu: ");
            if (pilihan == null) continue;
            try {
                switch (pilihan) {
                    case 1 -> tambahTugas();
                    case 2 -> tambahJadwal();
                    case 3 -> catatEnergi();
                    case 4 -> tandaiSelesai();
                    case 5 -> lihatPrioritas();
                    case 6 -> { planner.eksporFakta(FILE_FAKTA); System.out.println("Fakta ditulis ke " + FILE_FAKTA); }
                    case 7 -> System.out.println("Slot kosong: " + planner.hitungSlotKosong().stream().map(Planner::slotProlog).toList());
                    case 8 -> { planner.muatDataContoh(); System.out.println("Data contoh dimuat."); }
                    case 9 -> planner.getAktivitas().forEach(a -> System.out.println(a.getDeskripsi()));
                    case 10 -> hapusTugas();
                    case 11 -> hapusJadwal();
                    case 0 -> jalan = false;
                    default -> System.out.println("Menu tidak dikenal.");
                }
            } catch (DataTidakValidException | BentrokJadwalException e) {
                System.out.println("PERINGATAN: " + e.getMessage());
            } catch (java.io.IOException e) {
                System.out.println("Gagal menulis file: " + e.getMessage());
            }
        }
        System.out.println("Sampai jumpa.");
    }

    private void tambahTugas() throws DataTidakValidException {
        System.out.print("ID (mis. T001): ");
        String id = in.nextLine().trim().toUpperCase();
        System.out.print("Judul: ");
        String judul = in.nextLine().trim();
        Integer durasi = bacaAngka("Durasi (slot/jam): ");
        Integer sisaHari = bacaAngka("Deadline (berapa hari dari hari ini): ");
        if (durasi == null || sisaHari == null) return;
        System.out.print("Dependensi (ID dipisah koma, kosongkan jika tidak ada): ");
        String dep = in.nextLine().trim();
        List<String> daftarDep = Planner.parseDependensi(dep);
        System.out.print("Kebutuhan energi (rendah/sedang/tinggi): ");
        Energi e = Energi.dari(in.nextLine());
        planner.tambahTask(id, judul, durasi, sisaHari, daftarDep, e);
        System.out.println("Tugas " + id + " tersimpan.");
    }

    private void tambahJadwal() throws DataTidakValidException, BentrokJadwalException {
        System.out.print("ID jadwal (mis. K01): ");
        String id = in.nextLine().trim().toUpperCase();
        System.out.print("Judul: ");
        String judul = in.nextLine().trim();
        Integer mulai = bacaAngka("Jam mulai (8-20): ");
        Integer selesai = bacaAngka("Jam selesai (9-21): ");
        if (mulai == null || selesai == null) return;
        planner.tambahJadwal(id, judul, mulai, selesai);
        System.out.println("Jadwal " + id + " tersimpan.");
    }

    private void catatEnergi() throws DataTidakValidException {
        Integer jam = bacaAngka("Jam (8-20): ");
        if (jam == null) return;
        System.out.print("Level energi (rendah/sedang/tinggi): ");
        planner.catatEnergi(jam, Energi.dari(in.nextLine()));
        System.out.println("Energi tercatat.");
    }

    private void tandaiSelesai() throws DataTidakValidException {
        System.out.print("ID tugas yang selesai: ");
        planner.tandaiSelesai(in.nextLine().trim().toUpperCase());
        System.out.println("Ditandai selesai.");
    }

    private void hapusTugas() throws DataTidakValidException {
        System.out.print("ID tugas yang dihapus: ");
        String id = in.nextLine().trim().toUpperCase();
        planner.hapusTugas(id);
        System.out.println("Tugas " + id + " dihapus.");
    }

    private void hapusJadwal() throws DataTidakValidException {
        System.out.print("ID jadwal yang dihapus: ");
        String id = in.nextLine().trim().toUpperCase();
        planner.hapusJadwal(id);
        System.out.println("Jadwal " + id + " dihapus.");
    }

    private void lihatPrioritas() {
        List<Task> urut = planner.urutkanPrioritas();
        if (urut.isEmpty()) System.out.println("Tidak ada tugas yang belum selesai.");
        urut.forEach(t -> System.out.println(t.getDeskripsi()));
    }

    /** Mengembalikan null (dan menampilkan peringatan) jika input bukan angka; menu lalu diulang. */
    private Integer bacaAngka(String prompt) {
        System.out.print(prompt);
        String s = in.nextLine().trim();
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            System.out.println("PERINGATAN: '" + s + "' bukan angka. Coba lagi.");
            return null;
        }
    }
}