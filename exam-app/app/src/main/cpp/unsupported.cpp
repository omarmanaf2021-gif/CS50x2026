// Large models are not offered on 32-bit phones (see ModelStore.fits).
extern "C" int waraqati_no_large_models() { return 1; }
