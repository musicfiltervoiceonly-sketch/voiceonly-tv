# Clean Model Training Data Provenance (`DATA.md`)

Generated: `2026-12-15T07:12:27Z`

This document records **every** dataset, build-time audio tool, licence, official download URL, download timestamp, SHA-256 checksum, and filtering rule used to train the public/global universal-TV GTCRN models (`share/assets/gtcrn_k1.onnx` & `share/assets/gtcrn_simple.onnx`) **from scratch** (random PyTorch initialization).

## Strict Provenance Guarantees
- **Random initialization:** Zero DNS3 starting weights (`model_trained_on_dns3.tar` NOT used).
- **Zero copyrighted/NC/ND/teacher data:** No MUSDB18, no YouTube audio, no BS-RoFormer or Mel-Band RoFormer teacher labels, no unlicensed Quran/podcast recordings, no MTG-Jamendo, no MAESTRO, no Tarteel, no OpenSLR SLR132, no Choral/Cantoría/CSD (`CC BY-NC`), no SADA (`CC BY-NC-SA`), no Slakh2100/Lakh MIDI, and no user-uploaded FMA/Freesound tracks.
- **Clean instrumental boundaries:** NSynth `vocal` family (`instrument_family == 10`) is strictly excluded; MUSAN tracks with `vocals != N` or `CC-BY-SA`/`NC`/`ND` licenses are strictly excluded; General MIDI vocal/choir/SFX programs (`52, 53, 54, 85, 91, 120-127`) are strictly excluded from procedural FluidSynth synthesis.
- **Offline benchmark isolation:** Private `bench/` clips are used strictly offline for read-only evaluation — never in training or validation gradients.
- **Code & runtime licences:** GTCRN architecture (`train/model/`, Rong Xiaobin 2024) — **MIT**; ONNX Runtime — **MIT**.

## Dataset & Source Summary

| Group | Source | Licence | Homepage |
|---|---|---|---|
| `clartts_ar` | MBZUAI ClArTTS — Classical Arabic Speech (LibriVox public domain audiobook source) | **CC BY 4.0** | https://huggingface.co/datasets/MBZUAI/ClArTTS |
| `common_voice_ar` | Mozilla Common Voice 17.0 — Arabic Speech (via ungated CC0 mirror `fsicoli/common_voice_17_0`) | **CC0 1.0** | https://commonvoice.mozilla.org/ |
| `fleurs_ar` | Google FLEURS — Arabic (`ar_eg`) | **CC BY 4.0** | https://huggingface.co/datasets/google/fleurs |
| `gmd_drums` | Google Magenta Groove MIDI Dataset v1.0.0 — Real Acoustic Drum Kit Performances | **CC BY 4.0** | https://magenta.tensorflow.org/datasets/groove |
| `guitarset` | GuitarSet — Real Acoustic Guitar Recordings (Xi et al., NYU MARL, Zenodo 10.5281/zenodo.3371780) | **CC BY 4.0** | https://zenodo.org/records/3371780 |
| `incompetech` | Kevin MacLeod / Incompetech — Official Non-Vocal Instrumental Catalog (1,182 studio-mastered tracks; vocal/choir tracks excluded via official metadata) | **CC BY 4.0** | https://incompetech.com/music/royalty-free/ |
| `librispeech` | OpenSLR SLR12 — LibriSpeech (English speech, LibriVox public domain source) | **CC BY 4.0** | https://www.openslr.org/12 |
| `maqam_vocal` | Voices of the Mountains — Kurdish Bayati-Kurd Maqam Solo Vocal Dataset (Darvan Shvan Khairaldeen & Hossein Hassani, University of Kurdistan Hewler, Zenodo 10.5281/zenodo.21628262) | **CC BY 4.0** | https://zenodo.org/records/21628262 |
| `musan_music` | OpenSLR SLR17 — MUSAN `music/` subset (strictly filtered via official `ANNOTATIONS` & `LICENSE` to `vocals=N` and non-SA CC-BY / Public Domain tracks) | **CC BY 4.0 / Public Domain** | https://www.openslr.org/17 |
| `musicnet` | MusicNet — Studio/Concert Classical & Orchestral Recordings (Thickstun et al., Zenodo 10.5281/zenodo.5120004) | **CC BY 4.0 / Public Domain** | https://zenodo.org/records/5120004 |
| `nsynth` | Google Magenta NSynth — Isolated Musical Notes (STRICTLY excluding `instrument_family == 10` vocal clips) | **CC BY 4.0** | https://magenta.tensorflow.org/datasets/nsynth |
| `rirs` | OpenSLR SLR28 — RIRS_NOISES (Room Impulse Responses only; noise recordings excluded) | **Apache 2.0** | https://www.openslr.org/28 |
| `tools` | Build-time MIDI Synthesis Tools: FluidSynth v2.6.4 (LGPL-2.1 CLI, not linked into app) + FluidR3_GM.sf2 (MIT, Frank Wen / Debian `fluid-soundfont-gm`) | **MIT / LGPL-2.1 (tool)** | https://deb.debian.org/debian/pool/main/f/fluid-soundfont/ |
| `vocadito` | Vocadito — Multi-Language Solo Singing Voice Dataset (Bittner et al., Zenodo 10.5281/zenodo.5578807) | **CC BY 4.0** | https://zenodo.org/records/5578807 |
| `vocalset` | VocalSet v1.2 — Studio Solo Singing Voice (Wilkins et al., Zenodo 10.5281/zenodo.1442513) | **CC BY 4.0** | https://zenodo.org/records/1442513 |
| `waivops_edm` | WaivOps EDM-HSE — Studio-Mastered Electronic / House Loops (Zenodo 10.5281/zenodo.13769544) | **CC BY 4.0** | https://zenodo.org/records/13769544 |
| `procedural_dsp` | Original procedural multi-genre & Maqam MIDI composer rendered with `FluidR3_GM.sf2` (MIT) + pure NumPy/SciPy analog/FM/electronic DSP synthesizer | **MIT / Original** | Procedural offline synthesis |

## Prepared 16 kHz Mono Arrays (Strict Disjoint Splits)

| Array / Metric | Value |
|---|---|
| `incompetech_tracks` | `{"train": 1093, "val": 85}` |
| `inst_dsp_train` | `18.0` |
| `inst_dsp_val` | `1.5` |
| `inst_edm_train.npy` | `14.503` |
| `inst_edm_val.npy` | `1.501` |
| `inst_gmd_train.npy` | `8.065` |
| `inst_gmd_val.npy` | `2.284` |
| `inst_guitar_train.npy` | `4.999` |
| `inst_guitar_val.npy` | `0.936` |
| `inst_incompetech_train.npy` | `64.792` |
| `inst_incompetech_val.npy` | `4.296` |
| `inst_midi_train` | `55.0` |
| `inst_midi_val` | `3.0` |
| `inst_musan_train.npy` | `5.991` |
| `inst_musan_val.npy` | `0.164` |
| `inst_musicnet_train.npy` | `30.868` |
| `inst_musicnet_val.npy` | `2.552` |
| `inst_nsynth_train.npy` | `39.231` |
| `inst_nsynth_val.npy` | `2.325` |
| `musan_filter_counts` | `{"kept": 82, "excluded_vocals": 241, "excluded_license": 337}` |
| `nsynth_train_counts` | `{"string": 5625, "brass": 5625, "reed": 5625, "flute": 5249, "organ": 4500, "synth_lead": 4500, "guitar": 4500, "keyboard": 3750, "mallet": 2624, "bass": 3000}` |
| `nsynth_train_excluded_vocal` | `8974` |
| `nsynth_val_counts` | `{"string": 375, "brass": 375, "reed": 375, "flute": 350, "organ": 300, "synth_lead": 0, "guitar": 300, "keyboard": 250, "mallet": 175, "bass": 200}` |
| `nsynth_val_excluded_vocal` | `545` |
| `rirs_train` | `1200` |
| `rirs_val` | `200` |
| `singing_extra_counts` | `{"vocadito": 40, "maqam": 50, "lmssd_voc": 0, "lmssd_inst": 0, "lmssd_skipped_larynx": 138}` |
| `voice_ar_train.npy` | `74.492` |
| `voice_ar_train_breakdown` | `{"common_voice_h": 59.003, "fleurs_h": 4.802, "clartts_h": 10.687}` |
| `voice_ar_val.npy` | `20.491` |
| `voice_ar_val_breakdown` | `{"common_voice_h": 18.382, "fleurs_h": 1.873, "clartts_h": 0.236}` |
| `voice_en_train.npy` | `180.003` |
| `voice_en_val.npy` | `9.828` |
| `voice_sing2_train.npy` | `1.652` |
| `voice_sing2_val.npy` | `0.34` |
| `voice_sing_train.npy` | `6.846` |
| `voice_sing_val.npy` | `0.989` |

## Downloaded Archives & SHA-256 Checksums

| Group | File | Licence | Size (MB) | Downloaded (UTC) | SHA-256 | URL |
|---|---|---|---|---|---|---|
| `clartts_ar` | `test-00000-of-00001.parquet` | CC BY 4.0 | 68.7 | `2026-12-13T11:51:26Z` | `544164c6a4d48d6f2aff2c88419d7dcd453db93ff17948d7612f0099f238cd88` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/test-00000-of-00001.parquet |
| `clartts_ar` | `train-00000-of-00026.parquet` | CC BY 4.0 | 122.7 | `2026-12-13T11:51:34Z` | `acd3529ab9d71fe6e4f950d80ba7e9770b9f54cce13a4df42f361ccb28009711` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00000-of-00026.parquet |
| `clartts_ar` | `train-00001-of-00026.parquet` | CC BY 4.0 | 120.5 | `2026-12-13T11:51:33Z` | `5617ff7d584df18135cd236cdef0ec9a81f5abcd82e5d6f0e42db56a69bdc268` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00001-of-00026.parquet |
| `clartts_ar` | `train-00002-of-00026.parquet` | CC BY 4.0 | 120.2 | `2026-12-13T12:10:08Z` | `55c3372277afdae3386f394d6017e06b46e11e385ecad65eefc6a0ca5dfd1227` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00002-of-00026.parquet |
| `clartts_ar` | `train-00003-of-00026.parquet` | CC BY 4.0 | 119.8 | `2026-12-13T11:51:37Z` | `ce6b892439e7310f16c5211f452f5e2234fea3b3c7e04240d411c5a814dde022` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00003-of-00026.parquet |
| `clartts_ar` | `train-00004-of-00026.parquet` | CC BY 4.0 | 122.5 | `2026-12-13T11:51:41Z` | `0807fa8615786cc890661f410abef5bdb400827a268cb1954258f10fb1a66250` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00004-of-00026.parquet |
| `clartts_ar` | `train-00005-of-00026.parquet` | CC BY 4.0 | 122.5 | `2026-12-13T11:51:43Z` | `24937054cb76ecd5a3e90a275e862e354a1714bc95e654065910922fc020250f` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00005-of-00026.parquet |
| `clartts_ar` | `train-00006-of-00026.parquet` | CC BY 4.0 | 120.6 | `2026-12-13T12:10:13Z` | `23d5e4b416d2ab9718454357d0f055fb9bbd3960b64cee6d0faa34f58b6f8e72` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00006-of-00026.parquet |
| `clartts_ar` | `train-00007-of-00026.parquet` | CC BY 4.0 | 118.2 | `2026-12-13T11:51:46Z` | `6828cb6b21d2d4d848132af5f53c8d6d8217957634ca4329a4bfb55dea0f3948` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00007-of-00026.parquet |
| `clartts_ar` | `train-00008-of-00026.parquet` | CC BY 4.0 | 118.1 | `2026-12-13T11:51:49Z` | `b5972cd26c30f320a21480e79ec31a799b6b6841c444b5e5fe87d117b3ecb200` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00008-of-00026.parquet |
| `clartts_ar` | `train-00009-of-00026.parquet` | CC BY 4.0 | 120.8 | `2026-12-13T11:51:51Z` | `f92938b02e811190c7ca73906baefdd78093848a295141ba42fb7f925688d7a5` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00009-of-00026.parquet |
| `clartts_ar` | `train-00010-of-00026.parquet` | CC BY 4.0 | 123.1 | `2026-12-13T11:51:56Z` | `6f3ab1f918137b6ee0ad869424d1a52143f8abb4bef4f18d6e5292429e2d64c1` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00010-of-00026.parquet |
| `clartts_ar` | `train-00011-of-00026.parquet` | CC BY 4.0 | 118.3 | `2026-12-13T11:51:56Z` | `853959e05ba5a86b383f5f2d48980d72dbd434036884a69713755bed82d45414` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00011-of-00026.parquet |
| `clartts_ar` | `train-00012-of-00026.parquet` | CC BY 4.0 | 123.3 | `2026-12-13T12:10:19Z` | `95d1584382ece0aa7ba39073a47b26bb2f6c9f7ef9dce315bda66b392d1de6bb` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00012-of-00026.parquet |
| `clartts_ar` | `train-00013-of-00026.parquet` | CC BY 4.0 | 119.5 | `2026-12-13T11:52:03Z` | `32b8f95f29024300c7a495a1c430feb7bc7a05d83408fd02ed1e857d8856c3ef` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00013-of-00026.parquet |
| `clartts_ar` | `train-00014-of-00026.parquet` | CC BY 4.0 | 119.6 | `2026-12-13T11:52:03Z` | `797e37889a757f75d058e4afd06f89be295ee11be19a0ff63ecf8e329bbfd80c` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00014-of-00026.parquet |
| `clartts_ar` | `train-00015-of-00026.parquet` | CC BY 4.0 | 120.0 | `2026-12-13T11:52:06Z` | `a640fcd58b46fc6491324383ceaa88a858ef000a0e7e5f169f406fac6fbbcd7a` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00015-of-00026.parquet |
| `clartts_ar` | `train-00016-of-00026.parquet` | CC BY 4.0 | 117.9 | `2026-12-13T11:52:10Z` | `af5623f37e171d3d8bd08ee3d39d1a57e3c612c1191c9149fd64dd238cf576e9` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00016-of-00026.parquet |
| `clartts_ar` | `train-00017-of-00026.parquet` | CC BY 4.0 | 118.8 | `2026-12-13T11:52:10Z` | `1ed9e203f18f4bb5776fdddaa9d5a3a35722846c9d6b3912305ff92e45b5c036` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00017-of-00026.parquet |
| `clartts_ar` | `train-00018-of-00026.parquet` | CC BY 4.0 | 119.0 | `2026-12-13T11:52:14Z` | `a7725aa3bec62da7dcf6612f6a9f9007c460a4c957fa42d966676dc564575586` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00018-of-00026.parquet |
| `clartts_ar` | `train-00019-of-00026.parquet` | CC BY 4.0 | 120.4 | `2026-12-13T11:52:18Z` | `e0c9021530577de89c62be8146ea326ea54d977c270d554d06fda35915f26717` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00019-of-00026.parquet |
| `clartts_ar` | `train-00020-of-00026.parquet` | CC BY 4.0 | 119.9 | `2026-12-13T11:52:19Z` | `3ec4105bb24ce76a6785310e82e233c3a53110496d30f5e9fc4a618e8868907b` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00020-of-00026.parquet |
| `clartts_ar` | `train-00021-of-00026.parquet` | CC BY 4.0 | 119.3 | `2026-12-13T12:10:24Z` | `38062f52f34d1e954ad7b32135dbf16701e2bbdf6375efedb835549097007ac2` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00021-of-00026.parquet |
| `clartts_ar` | `train-00022-of-00026.parquet` | CC BY 4.0 | 121.5 | `2026-12-13T12:10:28Z` | `ec2ca615c2ef0a9f28dfc2cbf6cce72e5433cc7ecbf1065b0261de42d28c17d1` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00022-of-00026.parquet |
| `clartts_ar` | `train-00023-of-00026.parquet` | CC BY 4.0 | 124.0 | `2026-12-13T12:10:33Z` | `f488675fa6eae3a56db41d0ef061405422a153bd8c41b644025bc89f14107d41` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00023-of-00026.parquet |
| `clartts_ar` | `train-00024-of-00026.parquet` | CC BY 4.0 | 122.6 | `2026-12-13T12:10:40Z` | `ec392eaa0e616695ca59e65df68fda26da43cf0d6d592c43515429eb4f4cdc4f` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00024-of-00026.parquet |
| `clartts_ar` | `train-00025-of-00026.parquet` | CC BY 4.0 | 119.5 | `2026-12-13T12:10:46Z` | `97688fbd00d8559bbe8a8586960e95a7d914ed369410ddaf66c045a24e77851b` | https://huggingface.co/datasets/MBZUAI/ClArTTS/resolve/main/data/train-00025-of-00026.parquet |
| `common_voice_ar` | `ar_dev_0.tar` | CC0 1.0 | 301.5 | `2026-12-13T11:48:18Z` | `c3d949e351a10637d119480a404f738341a84eb43e9245eba48dad3e0740b5bd` | https://huggingface.co/datasets/fsicoli/common_voice_17_0/resolve/main/audio/ar/dev/ar_dev_0.tar |
| `common_voice_ar` | `ar_other_0.tar` | CC0 1.0 | 1092.9 | `2026-12-13T11:48:45Z` | `acfe44dbbfe745e5bef9b0975e9aecad164b0cdd37fd9bc3d49502cf611a6cd8` | https://huggingface.co/datasets/fsicoli/common_voice_17_0/resolve/main/audio/ar/other/ar_other_0.tar |
| `common_voice_ar` | `ar_other_1.tar` | CC0 1.0 | 34.9 | `2026-12-13T11:48:08Z` | `f6ba1a4b15da7701666422030c68b6d9b2960124f03ba13d9f497ef8c616e1a5` | https://huggingface.co/datasets/fsicoli/common_voice_17_0/resolve/main/audio/ar/other/ar_other_1.tar |
| `common_voice_ar` | `ar_test_0.tar` | CC0 1.0 | 312.5 | `2026-12-13T11:48:30Z` | `ecdde84e7a72682eb8be1320a0141b4825fee2e94223ad4a157144c26bd4f304` | https://huggingface.co/datasets/fsicoli/common_voice_17_0/resolve/main/audio/ar/test/ar_test_0.tar |
| `common_voice_ar` | `ar_train_0.tar` | CC0 1.0 | 722.2 | `2026-12-13T11:48:04Z` | `bd5b59f436a152bb036cccec5e349da03f72a30407189595851b699d222614ef` | https://huggingface.co/datasets/fsicoli/common_voice_17_0/resolve/main/audio/ar/train/ar_train_0.tar |
| `fleurs_ar` | `ar_eg_dev.tar.gz` | CC BY 4.0 | 162.7 | `2026-12-13T11:48:55Z` | `22271b3500c0e952aedbf0a6d7d3b959a91e1f02612293dce761fe5c87b66117` | https://huggingface.co/datasets/google/fleurs/resolve/main/data/ar_eg/audio/dev.tar.gz |
| `fleurs_ar` | `ar_eg_test.tar.gz` | CC BY 4.0 | 243.5 | `2026-12-13T11:49:03Z` | `787dc348725c0924ff58c8e379d4ef41a7e488dc2ab2990a0eba4a063856edb1` | https://huggingface.co/datasets/google/fleurs/resolve/main/data/ar_eg/audio/test.tar.gz |
| `fleurs_ar` | `ar_eg_train.tar.gz` | CC BY 4.0 | 1113.7 | `2026-12-13T11:49:06Z` | `b19fa9435c0d7587bf0ede7c9da134567b2eb55a06e2e7523547f0a6fcb3eef7` | https://huggingface.co/datasets/google/fleurs/resolve/main/data/ar_eg/audio/train.tar.gz |
| `gmd_drums` | `groove-v1.0.0.zip` | CC BY 4.0 | 5111.6 | `2026-12-14T08:14:30Z` | `21559feb2f1c96ca53988fd4d7060b1f2afe1d854fb2a8dcea5ff95cf3cce7e9` | https://storage.googleapis.com/magentadata/datasets/groove/groove-v1.0.0.zip |
| `guitarset` | `audio_mono-mic.zip` | CC BY 4.0 | 656.9 | `2026-12-14T08:10:25Z` | `237cdc58353d25c3c9683f4565a0f1cf2db30a9051abca545a919f8f1296dc28` | https://zenodo.org/api/records/3371780/files/audio_mono-mic.zip/content |
| `guitarset` | `audio_mono-pickup_mix.zip` | CC BY 4.0 | 683.1 | `2026-12-14T08:16:48Z` | `8cd6af47282b15e51d82fc9657adb3d585defb55ebc473958c145ccec3907336` | https://zenodo.org/api/records/3371780/files/audio_mono-pickup_mix.zip/content |
| `incompetech` | `incompetech_manifest.json` | CC BY 4.0 | 9249.6 | `2026-12-14T22:58:04Z` | `2054eb2e885d640b1b2a3ff82fdb7f9ad244aac85822aa2fc38cdeb1efac8753` | https://incompetech.com/music/royalty-free/pieces.json |
| `librispeech` | `dev-clean.tar.gz` | CC BY 4.0 | 337.9 | `2026-12-13T11:47:39Z` | `76f87d090650617fca0cac8f88b9416e0ebf80350acb97b343a85fa903728ab3` | https://www.openslr.org/resources/12/dev-clean.tar.gz |
| `librispeech` | `test-clean.tar.gz` | CC BY 4.0 | 346.7 | `2026-12-13T11:47:51Z` | `39fde525e59672dc6d1551919b1478f724438a95aa55f874b576be21967e6c23` | https://www.openslr.org/resources/12/test-clean.tar.gz |
| `librispeech` | `train-clean-100.tar.gz` | CC BY 4.0 | 6387.3 | `2026-12-13T12:06:41Z` | `d4ddd1d5a6ab303066f14971d768ee43278a5f2a0aa43dc716b0e64ecbbbf6e2` | https://www.openslr.org/resources/12/train-clean-100.tar.gz |
| `librispeech` | `train-clean-360.tar.gz` | CC BY 4.0 | 23049.5 | `2026-12-13T12:22:17Z` | `146a56496217e96c14334a160df97fffedd6e0a04e66b9c5af0d40be3c792ecf` | https://www.openslr.org/resources/12/train-clean-360.tar.gz |
| `maqam_vocal` | `voices_of_the_mountains_dataset_v1_0_1.zip` | CC BY 4.0 | 599.7 | `2026-12-14T20:33:15Z` | `e975a6752f11ca14c133a791b5a61facb58b1329ae83752e0ee5a71da8707dd2` | https://zenodo.org/api/records/21628262/files/voices_of_the_mountains_dataset_v1_0_1.zip/content |
| `musan_music` | `musan.tar.gz` | CC BY 4.0 / Public Domain | 11086.1 | `2026-12-14T09:36:22Z` | `86d1061c7e15b5c9e906777685c519701df51bfde3001e1070dcc9ffac955ee1` | https://www.openslr.org/resources/17/musan.tar.gz |
| `musicnet` | `musicnet.tar.gz` | CC BY 4.0 / Public Domain | 11097.4 | `2026-12-14T09:34:48Z` | `f26e6d023b7a62cd54d8f2b0533b88f549c30e3fad0aa546d1ea24aefba28fca` | https://zenodo.org/api/records/5120004/files/musicnet.tar.gz/content |
| `musicnet` | `musicnet_metadata.csv` | CC BY 4.0 | 0.0 | `2026-12-14T08:05:20Z` | `1308d938bafb594e3b0471f2bdda3630da352f881857f265f92114cf398de7ca` | https://zenodo.org/api/records/5120004/files/musicnet_metadata.csv/content |
| `nsynth` | `nsynth-test.jsonwav.tar.gz` | CC BY 4.0 | 349.5 | `2026-12-13T12:08:53Z` | `0f9ba5d62beba9ec4612f918d19f5e87a681822f1c566124f05fe8b27a51934c` | http://download.magenta.tensorflow.org/datasets/nsynth/nsynth-test.jsonwav.tar.gz |
| `nsynth` | `nsynth-train.jsonwav.tar.gz` | CC BY 4.0 | 23815.3 | `2026-12-13T12:35:10Z` | `15c5100fc40c3a262f9b42707c15ffed30b8fec58c0d9b88d4136f6cb1fddefe` | http://download.magenta.tensorflow.org/datasets/nsynth/nsynth-train.jsonwav.tar.gz |
| `nsynth` | `nsynth-valid.jsonwav.tar.gz` | CC BY 4.0 | 1068.8 | `2026-12-13T12:08:34Z` | `00dea2645fbe0069258567da30807a90825e0bab54c077d6481f253096c4e2a0` | http://download.magenta.tensorflow.org/datasets/nsynth/nsynth-valid.jsonwav.tar.gz |
| `rirs` | `rirs_noises.zip` | Apache 2.0 | 1311.2 | `2026-12-13T12:10:03Z` | `3b50cfde915b3984738169b4beb341e9f6b8062ae4c2076146c5db71c2c05dc7` | https://www.openslr.org/resources/28/rirs_noises.zip |
| `tools` | `fluid-soundfont-gm_3.1-5.3_all.deb` | MIT | 119.6 | `2026-12-13T11:51:22Z` | `6f531493ac4e4d9772fd96b2488ea1790af81c196135fbdd25997da0781fc60e` | https://deb.debian.org/debian/pool/main/f/fluid-soundfont/fluid-soundfont-gm_3.1-5.3_all.deb |
| `tools` | `fluidsynth-v2.6.4-win10-x64-cpp11.zip` | LGPL-2.1 (build-time tool only) | 2.7 | `2026-12-13T11:51:11Z` | `c61d0a5df1228b67efed6d7265ca51075153f6d7edb5d38bbb5fc4b806282ac4` | https://github.com/FluidSynth/fluidsynth/releases/download/v2.6.4/fluidsynth-v2.6.4-win10-x64-cpp11.zip |
| `vocadito` | `vocadito.zip` | CC BY 4.0 | 58.5 | `2026-12-14T20:23:21Z` | `e0d6b99d3f9c594afe5ae5c4d7bdacebe569e53b809e90b89d1c771c4f9990e3` | https://zenodo.org/api/records/5578807/files/vocadito.zip/content |
| `vocalset` | `VocalSet11.zip` | CC BY 4.0 | 2077.2 | `2026-12-13T18:36:24Z` | `df3dbe37b3dd840dce4bf7a4d2545d36daf38abc63a368f0e2003764aa7fa124` | https://zenodo.org/api/records/1442513/files/VocalSet11.zip/content |
| `waivops_edm` | `edm_hse_id_001-004_wav.tar.gz` | CC BY 4.0 | 7597.1 | `2026-12-14T09:18:23Z` | `2c129321293e3c0bc3fb650b6ad0208d8efbc380a5d0dab00db2ad4b80119e24` | https://zenodo.org/api/records/13769544/files/edm_hse_id_001-004_wav.tar.gz/content |

## Required Attribution Notices (For App Credits & Website)
- **GTCRN:** Rong Xiaobin et al., *GTCRN: A Speech Enhancement Model Requiring Ultralow Computational Resources*, ICASSP 2024 (MIT License).
- **ONNX Runtime:** Microsoft Corporation (MIT License).
- **LibriSpeech:** Vassil Panayotov et al., OpenSLR SLR12 (CC BY 4.0).
- **Mozilla Common Voice (Arabic):** Mozilla Foundation & contributors (CC0 1.0 Public Domain).
- **Google FLEURS (Arabic):** Conneau et al., Google Research (CC BY 4.0).
- **ClArTTS:** Kulkarni et al., MBZUAI (CC BY 4.0).
- **VocalSet:** Julia Wilkins, Prem Seetharaman, Alison Wahl, Bryan Pardo (CC BY 4.0).
- **NSynth:** Jesse Engel et al., Google Magenta (CC BY 4.0).
- **RIRS_NOISES:** Tom Ko et al., OpenSLR SLR28 (Apache License 2.0).
- **FluidR3_GM SoundFont:** Frank Wen, packaged by Debian `fluid-soundfont-gm` (MIT License).
- **MUSAN (`music/` non-vocal subset):** David Snyder, Guoguo Chen, Daniel Povey, OpenSLR SLR17 (CC BY 4.0 / Public Domain).
- **MusicNet:** John Thickstun, Zaid Harchaoui, Sham M. Kakade, Zenodo 5120004 (CC BY 4.0 / Public Domain).
- **Groove MIDI Dataset:** Jon Gillick, Adam Roberts, Jesse Engel, Douglas Eck, David Bamman, Google Magenta (CC BY 4.0).
- **GuitarSet:** Qingyang Xi, Rachel M. Bittner, Johan Pauwels, Xuzhou Ye, Juan Pablo Bello, Zenodo 3371780 (CC BY 4.0).
- **WaivOps EDM-HSE:** WaivOps, Zenodo 13769544 (CC BY 4.0).
- **Kevin MacLeod / Incompetech:** Kevin MacLeod (incompetech.com), non-vocal catalog (CC BY 4.0).
- **Vocadito:** Rachel M. Bittner et al., Zenodo 5578807 (CC BY 4.0).
- **Voices of the Mountains (Bayati-Kurd Maqam):** Darvan Shvan Khairaldeen & Hossein Hassani, University of Kurdistan Hewler, Zenodo 21628262 (CC BY 4.0).

See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for full MIT, BSD-3-Clause (XNNPACK), Apache 2.0, and CC BY 4.0 copyright notices and license texts.

## Exported Production ONNX Models (`clean_v5_75k`)
- **Checkpoint:** `clean_v5` step `75,000` (`16 ch`, aligned `2`-frame / `32 ms` look-ahead, fine-tuned from 100% from-scratch `clean_v4` on the 56 verified archives above)
- **Exported:** `2026-12-16` (streaming vs offline max rel. error: `3.07e-4` `K=1`, `2.42e-4` `K=4`)
- **`share/assets/gtcrn_k1.onnx` (`K=1`, Low-Latency):** `46aff71e38b494aa1d3b663e6b642a44a2fe4fc29c9ac70dad15abac7cc2e82c`
- **`share/assets/gtcrn_simple.onnx` (`K=4`, Lite):** `6d4661f2c16f2161d5c315acd63ecc6325e3f8be06ed8cd29069b8f55b154534`
