% =====================================================================
% uji_query.pl - Uji otomatis query Prolog
% Jalankan:  swipl -q -s prolog/uji_query.pl -g jalankan_uji -t halt
% (memuat aturan.pl + fakta.pl hasil ekspor Java dengan data contoh)
% =====================================================================

:- ensure_loaded(aturan).

cek(Nama, Goal) :-
    (   \+ \+ catch(Goal, _, fail)
    ->  format("PASS  ~w~n", [Nama])
    ;   format("FAIL  ~w~n", [Nama]), assertz(gagal(Nama))
    ).

:- dynamic gagal/1.

jalankan_uji :-
    retractall(gagal(_)),
    % Q1 gagal: t003 belum siap karena t002 belum selesai
    cek('Q1 layak(t003,jam09) = false', \+ layak(t003, jam09)),
    % Q2 positif
    cek('Q2 layak(t002,jam09) = true', layak(t002, jam09)),
    % Q3 multi-solusi (backtracking)
    cek('Q3 layak(T,jam09) = {t002,t004}',
        ( findall(T, layak(T, jam09), L), msort(L, [t002, t004]) )),
    % Q4 rekursif
    cek('Q4 dependensi_total(t003,D) = {t002,t001}',
        ( findall(D, dependensi_total(t003, D), L), msort(L, [t001, t002]) )),
    % Q5 gabungan
    cek('Q5 rekomendasi(T,S) = 3 pasangan',
        ( findall(T-S, rekomendasi(T, S), L), msort(L, [t002-jam09, t004-jam09, t004-jam10]) )),
    % Q6 backtracking urutan
    cek('Q6 urutan_valid(U) = 3 urutan, t002 sebelum t003',
        ( findall(U, urutan_valid(U), L), length(L, 3),
          forall(member(U, L), ( nth0(I2, U, t002), nth0(I3, U, t003), I2 < I3 )) )),
    % Q7 batas: energi jam10 (sedang) tidak cukup untuk t002 (tinggi)
    cek('Q7 layak(t002,jam10) = false', \+ layak(t002, jam10)),
    % Q8 tugas selesai tidak siap
    cek('Q8 siap(t001) = false (sudah selesai)', \+ siap(t001)),
    % Q9 siklus: data melingkar sengaja dibuat, harus berhenti dan terdeteksi
    cek('Q9 ada_siklus(x1) pada data melingkar (tidak infinite loop)', uji_siklus),
    % Q10 tidak ada siklus pada data normal
    cek('Q10 ada_siklus(t003) = false', \+ ada_siklus(t003)),
    % Q11 fitur baru: saran_hari_ini = satu urutan valid (t002 sebelum t003)
    cek('Q11 saran_hari_ini(U): 3 tugas, t002 sebelum t003',
        ( saran_hari_ini(U), length(U, 3),
          nth0(I2, U, t002), nth0(I3, U, t003), I2 < I3 )),
    % Q12 deterministik: tepat satu jawaban meski urutan_valid punya 3
    cek('Q12 saran_hari_ini(U) tepat satu solusi',
        ( findall(U, saran_hari_ini(U), L), length(L, 1) )),
    ( gagal(_) -> format("~nADA UJI GAGAL~n"), halt(1) ; format("~nSEMUA UJI LULUS~n") ).

uji_siklus :-
    assertz(tugas(x1)), assertz(tugas(x2)),
    assertz(bergantung(x1, x2)), assertz(bergantung(x2, x1)),
    ( ada_siklus(x1), \+ urutan_valid_siklus ->  R = true ; R = false ),
    retract(tugas(x1)), retract(tugas(x2)),
    retract(bergantung(x1, x2)), retract(bergantung(x2, x1)),
    R == true.

% dengan siklus, tidak boleh ada urutan valid untuk {x1,x2}
urutan_valid_siklus :-
    permutation([x1, x2], U), urutan_ok(U).