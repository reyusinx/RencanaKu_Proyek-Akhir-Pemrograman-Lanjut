import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Pengelola koleksi aktivitas, validasi, pengurutan prioritas, perhitungan slot kosong, dan ekspor fakta ke Prolog. */
public class Planner {
    // Sumber kebenaran rentang jam ada di FixedSchedule (JAM_MAX eksklusif -> slot terakhir = JAM_MAX - 1).
    public static final int SLOT_MIN = FixedSchedule.JAM_MIN;
    public static final int SLOT_MAX = FixedSchedule.JAM_MAX - 1; // slot terakhir: jam20 (20:00-21:00)
    /** Lokasi file fakta Prolog, dipakai bersama oleh RencanakuApp dan RencanakuGUI. */
    public static final Path FILE_FAKTA = Path.of("prolog", "fakta.pl");

    private final LocalDate hariIni;
    private final List<Activity> aktivitas = new ArrayList<>();          // loop polimorfik Task + FixedSchedule
    private final Map<String, Task> tugas = new LinkedHashMap<>();        // lookup ID + cek duplikat
    private final List<EnergiLog> logEnergi = new ArrayList<>();

    public Planner(LocalDate hariIni) { this.hariIni = hariIni; }

    public LocalDate getHariIni() { return hariIni; }
    public List<Activity> getAktivitas() { return List.copyOf(aktivitas); }
    public Map<String, Task> getTugas() { return Map.copyOf(tugas); }
    public List<EnergiLog> getLogEnergi() { return List.copyOf(logEnergi); }

    // ---------- J1 + J2: kelola dan validasi ----------

    public Task tambahTask(String id, String judul, int durasiSlot, int sisaHari,
                           List<String> dependensi, Energi energi) throws DataTidakValidException {
        if (sisaHari < 0)
            throw new DataTidakValidException("Deadline tidak boleh sebelum hari ini (sisa hari negatif).");
        Task t = new Task(id, judul, durasiSlot, hariIni.plusDays(sisaHari), dependensi, energi);
        t.validate();
        if (idSudahDipakai(id))
            throw new DataTidakValidException("ID '" + id + "' sudah dipakai.");
        for (String d : dependensi) {
            if (!tugas.containsKey(d))
                throw new DataTidakValidException("Dependensi '" + d + "' tidak ditemukan. Tambahkan tugas itu dulu.");
        }
        tugas.put(id, t);
        aktivitas.add(t);
        return t;
    }

    public FixedSchedule tambahJadwal(String id, String judul, int jamMulai, int jamSelesai)
            throws DataTidakValidException, BentrokJadwalException {
        FixedSchedule baru = new FixedSchedule(id, judul, jamMulai, jamSelesai);
        baru.validate();
        if (idSudahDipakai(id))
            throw new DataTidakValidException("ID '" + id + "' sudah dipakai.");
        for (Activity a : aktivitas) {
            if (a instanceof FixedSchedule lama && lama.bentrokDengan(baru))
                throw new BentrokJadwalException("Jadwal bentrok dengan " + lama.getDeskripsi());
        }
        aktivitas.add(baru);
        return baru;
    }

    /** J4: catat energi. Satu jam hanya punya satu catatan (yang baru menimpa yang lama). */
    public void catatEnergi(int jam, Energi level) throws DataTidakValidException {
        if (jam < SLOT_MIN || jam > SLOT_MAX)
            throw new DataTidakValidException("Jam harus di rentang " + SLOT_MIN + "-" + SLOT_MAX + ".");
        if (level == null)
            throw new DataTidakValidException("Level energi wajib diisi.");
        logEnergi.removeIf(e -> e.getJam() == jam);
        logEnergi.add(new EnergiLog(jam, level));
    }

    public void tandaiSelesai(String id) throws DataTidakValidException {
        Task t = tugas.get(id);
        if (t == null) throw new DataTidakValidException("Tugas '" + id + "' tidak ditemukan.");
        t.tandaiSelesai();
    }

    /** Hapus tugas. Ditolak jika tugas lain (selesai atau belum) masih menyimpan ID ini di dependensinya. */
    public void hapusTugas(String id) throws DataTidakValidException {
        Task t = tugas.get(id);
        if (t == null) throw new DataTidakValidException("Tugas '" + id + "' tidak ditemukan.");
        for (Task lain : tugas.values()) {
            if (lain != t && lain.getDependensi().contains(id))
                throw new DataTidakValidException("Tugas '" + id + "' tidak bisa dihapus: masih menjadi dependensi "
                        + lain.getId() + ". Hapus " + lain.getId() + " lebih dulu.");
        }
        tugas.remove(id);
        aktivitas.remove(t);
    }

    /** Hapus jadwal tetap berdasarkan ID. */
    public void hapusJadwal(String id) throws DataTidakValidException {
        FixedSchedule target = null;
        for (Activity a : aktivitas)
            if (a instanceof FixedSchedule f && f.getId().equals(id)) target = f;
        if (target == null) throw new DataTidakValidException("Jadwal '" + id + "' tidak ditemukan.");
        aktivitas.remove(target);
    }

    /** Pecah input dependensi "T001, T002" menjadi daftar ID; token kosong (mis. "T001,,T002") dibuang. */
    public static List<String> parseDependensi(String teks) {
        if (teks == null) return new ArrayList<>();
        return java.util.Arrays.stream(teks.split(","))
                .map(s -> s.trim().toUpperCase())
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private boolean idSudahDipakai(String id) {
        return aktivitas.stream().anyMatch(a -> a.getId().equals(id));
    }

    // ---------- J3: prioritas (Stream 1) ----------

    /** Tugas belum selesai, urut deadline terdekat lalu durasi terpendek. Hanya untuk tampilan. */
    public List<Task> urutkanPrioritas() {
        return tugas.values().stream()
                .filter(t -> !t.isSelesai())
                .sorted(Comparator.comparing(Task::getDeadline).thenComparingInt(Task::getDurasiSlot))
                .collect(Collectors.toList());
    }

    // ---------- Slot kosong (Stream 2) ----------

    public List<Integer> hitungSlotKosong() {
        List<FixedSchedule> jadwal = aktivitas.stream()
                .filter(a -> a instanceof FixedSchedule)
                .map(a -> (FixedSchedule) a)
                .collect(Collectors.toList());
        return IntStream.rangeClosed(SLOT_MIN, SLOT_MAX)
                .filter(j -> jadwal.stream().noneMatch(s -> s.mencakupSlot(j)))
                .boxed()
                .collect(Collectors.toList());
    }

    // ---------- Ekspor fakta untuk Prolog ----------

    public static String idProlog(String idJava) { return idJava.toLowerCase(); }
    public static String slotProlog(int jam) { return String.format("jam%02d", jam); }

    public String buatFakta() {
        StringBuilder sb = new StringBuilder();
        sb.append("% File ini dihasilkan otomatis oleh Planner.eksporFakta(). Jangan diedit manual.\n");
        sb.append("% Dibuat untuk hari ini = ").append(hariIni).append(" (deadline = sisa hari dari tanggal itu)\n");
        sb.append(":- dynamic tugas/1, durasi/2, deadline/2, bergantung/2, selesai/1,\n");
        sb.append("          energi_tugas/2, energi_user/2, slot_kosong/1.\n\n");

        for (Task t : tugas.values()) sb.append("tugas(").append(idProlog(t.getId())).append(").\n");
        for (Task t : tugas.values())
            sb.append("durasi(").append(idProlog(t.getId())).append(", ").append(t.getDurasiSlot()).append(").\n");
        for (Task t : tugas.values())
            sb.append("deadline(").append(idProlog(t.getId())).append(", ").append(t.sisaHari(hariIni)).append(").\n");
        for (Task t : tugas.values())
            for (String d : t.getDependensi())
                sb.append("bergantung(").append(idProlog(t.getId())).append(", ").append(idProlog(d)).append(").\n");
        for (Task t : tugas.values())
            if (t.isSelesai()) sb.append("selesai(").append(idProlog(t.getId())).append(").\n");
        for (Task t : tugas.values())
            sb.append("energi_tugas(").append(idProlog(t.getId())).append(", ")
              .append(t.getKebutuhanEnergi().keProlog()).append(").\n");
        for (EnergiLog e : logEnergi)
            sb.append("energi_user(").append(slotProlog(e.getJam())).append(", ")
              .append(e.getLevel().keProlog()).append(").\n");
        for (int j : hitungSlotKosong())
            sb.append("slot_kosong(").append(slotProlog(j)).append(").\n");
        return sb.toString();
    }

    public void eksporFakta(Path tujuan) throws IOException {
        if (tujuan.getParent() != null) Files.createDirectories(tujuan.getParent());
        Files.writeString(tujuan, buatFakta());
    }

        /** Data contoh = data yang dipakai di LKM M12 (4 tugas), supaya reviewer M14 bisa langsung mencoba.
     *  Tolak jika sudah ada data, agar tidak muncul error "ID duplikat" yang membingungkan. */
    public void muatDataContoh() throws DataTidakValidException, BentrokJadwalException {
        if (!tugas.isEmpty() || !aktivitas.isEmpty() || !logEnergi.isEmpty()) {
            throw new DataTidakValidException(
                "Data sudah ada (" + tugas.size() + " tugas, "
                + aktivitas.size() + " aktivitas, "
                + logEnergi.size() + " catatan energi). "
                + "Restart aplikasi jika ingin memuat ulang data contoh.");
        }
        tambahTask("T001", "Laporan", 2, 1, List.of(), Energi.SEDANG);
        tambahTask("T002", "Slide", 1, 2, List.of("T001"), Energi.TINGGI);
        tambahTask("T003", "Presentasi", 1, 4, List.of("T002"), Energi.SEDANG);
        tambahTask("T004", "Tugas Basis Data", 2, 1, List.of(), Energi.SEDANG);
        tandaiSelesai("T001");
        tambahJadwal("K01", "Kuliah Pemrograman Lanjut", 13, 15);
        catatEnergi(9, Energi.TINGGI);
        catatEnergi(10, Energi.SEDANG);
    }
}