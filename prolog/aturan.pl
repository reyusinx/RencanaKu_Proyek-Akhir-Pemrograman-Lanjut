% =====================================================================
% aturan.pl - Aturan penalaran Rencanaku (ditulis manual, TIDAK ditimpa Java)
% fakta.pl dihasilkan Java lewat Planner.eksporFakta()
% Jalankan:  swipl -s prolog/aturan.pl     (fakta.pl ikut dimuat)
% =====================================================================

:- ensure_loaded(fakta).

% ---- Konstanta: tingkat energi (sama dengan urutan enum Energi di Java)
tingkat(rendah, 1).
tingkat(sedang, 2).
tingkat(tinggi, 3).

% ---- R1: tugas siap = belum selesai dan semua dependensi langsungnya sudah selesai
siap(T) :-
    tugas(T),
    \+ selesai(T),
    \+ ( bergantung(T, D), \+ selesai(D) ).

% ---- R2: energi slot cukup untuk tugas (energi slot >= kebutuhan tugas)
energi_cukup(T, S) :-
    energi_tugas(T, KT),
    energi_user(S, KU),
    tingkat(KT, NT),
    tingkat(KU, NU),
    NU >= NT.

% ---- R3 (multi-kondisi): tugas layak di slot jika siap, slot kosong, energi cukup
layak(T, S) :-
    siap(T),
    slot_kosong(S),
    energi_cukup(T, S).

% ---- R4: rekomendasi = layak dan deadline <= 2 hari (2 = parameter, bukan klaim optimal)
rekomendasi(T, S) :-
    layak(T, S),
    deadline(T, H),
    H =< 2.

% ---- R5 (REKURSIF): semua dependensi langsung maupun tidak langsung
% visited list V mencegah loop tanpa akhir jika dependensi membentuk siklus.
dependensi_total(T, D) :-
    dependensi_total(T, D, [T]).

dependensi_total(T, D, _) :-          % base case: dependensi langsung
    bergantung(T, D).
dependensi_total(T, D, V) :-          % recursive case: turun satu level
    bergantung(T, X),
    \+ member(X, V),
    dependensi_total(X, D, [X|V]).

% ---- R6: deteksi siklus (tugas bergantung pada dirinya sendiri secara tidak langsung)
ada_siklus(T) :-
    dependensi_total(T, T).

% ---- R7 (BACKTRACKING): urutan kerja tugas yang belum selesai tanpa melanggar dependensi
urutan_valid(U) :-
    findall(T, (tugas(T), \+ selesai(T)), Sisa),
    permutation(Sisa, U),
    urutan_ok(U).

% urutan_ok/1 juga rekursif: tidak boleh ada tugas yang bergantung pada tugas SETELAHNYA
urutan_ok([]).
urutan_ok([T|Rest]) :-
    \+ ( member(X, Rest), dependensi_total(T, X) ),
    urutan_ok(Rest).

% ---- R8 (FITUR BARU): saran urutan kerja hari ini = SATU urutan valid pertama.
% Keluaran hanya urutan tugas (bukan jam). once/1 menghentikan backtracking
% setelah solusi pertama, jadi tidak menyusun semua permutasi.
saran_hari_ini(U) :-
    once(urutan_valid(U)).