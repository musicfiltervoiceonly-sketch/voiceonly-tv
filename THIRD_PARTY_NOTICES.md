# Third-Party Licenses & Notices — Voice Only (`org.voiceonly.tv`)

This file provides copyright notices, license texts, and attributions for all third-party software components, runtime libraries, soundfonts, and AI training datasets used by **Voice Only (`org.voiceonly.tv`)**.

---

## 1. Software & Runtime Components

### 1.1 Microsoft ONNX Runtime (`onnxruntime-android` 1.20.0, bundled via `ort/ort.aar`)

- **License:** MIT License
- **Upstream:** https://github.com/microsoft/onnxruntime
- **Full Third-Party Notices (bundled native dependencies inside `libonnxruntime.so`, including XNNPACK [BSD-3-Clause], Eigen [MPL-2.0 / BSD], Protobuf [BSD-3-Clause], Abseil [Apache-2.0], FlatBuffers [Apache-2.0], pthreadpool [BSD-2-Clause], cpuinfo [BSD-2-Clause], FP16 [MIT], FXdiv [MIT], SafeInt [MIT], ONNX [Apache-2.0]):**
  https://github.com/microsoft/onnxruntime/blob/v1.20.0/ThirdPartyNotices.txt

```text
MIT License

Copyright (c) Microsoft Corporation

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

#### XNNPACK (statically linked inside `libonnxruntime.so`)

```text
Copyright (c) Facebook, Inc. and its affiliates.
Copyright 2019 Google LLC

Redistribution and use in source and binary forms, with or without modification,
are permitted provided that the following conditions are met:

* Redistributions of source code must retain the above copyright notice, this
  list of conditions and the following disclaimer.
* Redistributions in binary form must reproduce the above copyright notice,
  this list of conditions and the following disclaimer in the documentation
  and/or other materials provided with the distribution.
* Neither the name of Facebook nor the names of its contributors may be used to
  endorse or promote products derived from this software without specific prior
  written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR
ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
(INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON
ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
(INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
```

### 1.2 GTCRN Neural Architecture (`Xiaobin-Rong/gtcrn`)

- **License:** MIT License
- **Upstream:** https://github.com/Xiaobin-Rong/gtcrn
- **Modifications:** Adapted streaming state export (`K=1` / `K=4`) and aligned 2-frame look-ahead (`la=2`), trained from random initialization exclusively on clean-licensed datasets listed in [DATA.md](DATA.md).

```text
MIT License

Copyright (c) 2024 Rong Xiaobin

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

### 1.3 FluidR3_GM SoundFont (`fluid-soundfont-gm` 3.1-5.3)

- **License:** MIT License
- **Usage:** Used offline to synthesize instrumental audio for training (`clean_v5_75k`), the bundled 5-second on-TV demo (`share/assets/test_clip.pcm`), and the 15-second website Before/After demo (`website/audio/demo-{before,after}.mp3`).

```text
MIT License

Copyright (c) 2000-2002, 2008 Frank Wen

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

---

## 2. Training & Demo Audio Datasets (CC BY 4.0, CC0 1.0, Apache 2.0)

All training datasets were resampled to 16 kHz mono, silence-trimmed, normalized, and synthetically mixed/augmented to train the `clean_v5_75k` weights from scratch (no raw audio recordings from CC BY / Apache datasets are redistributed in the APK).

| Dataset | Creators / Attribution | License & URI | Source |
|---|---|---|---|
| **LibriSpeech (SLR12)** | Vassil Panayotov, Guoguo Chen, Daniel Povey, Sanjeev Khudanpur | CC BY 4.0 — https://creativecommons.org/licenses/by/4.0/ | https://www.openslr.org/12 |
| **Mozilla Common Voice 17.0 (Arabic)** | Mozilla Foundation & contributors (also used in `test_clip.pcm` and `website/audio/`) | CC0 1.0 — https://creativecommons.org/publicdomain/zero/1.0/ | https://commonvoice.mozilla.org |
| **Google FLEURS (Arabic)** | Alexis Conneau et al., Google Research | CC BY 4.0 — https://creativecommons.org/licenses/by/4.0/ | https://huggingface.co/datasets/google/fleurs |
| **MBZUAI ClArTTS** | Ajinkya Kulkarni et al., MBZUAI | CC BY 4.0 — https://creativecommons.org/licenses/by/4.0/ | https://huggingface.co/datasets/MBZUAI/ClArTTS |
| **VocalSet 1.1 / 1.2** | Julia Wilkins, Prem Seetharaman, Alison Wahl, Bryan Pardo | CC BY 4.0 — https://creativecommons.org/licenses/by/4.0/ | https://zenodo.org/records/1442513 |
| **Vocadito** | Rachel M. Bittner, Katherine Pasalo, Juan Jose Bosch, Gabriel Meseguer-Brocal, David Rubinstein | CC BY 4.0 — https://creativecommons.org/licenses/by/4.0/ | https://zenodo.org/records/5578807 |
| **Voices of the Mountains** | Darvan Shvan Khairaldeen & Hossein Hassani, University of Kurdistan Hewler | CC BY 4.0 — https://creativecommons.org/licenses/by/4.0/ | https://zenodo.org/records/21628262 |
| **Incompetech Non-Vocal Music** | Music by Kevin MacLeod (https://incompetech.com) | CC BY 4.0 — https://creativecommons.org/licenses/by/4.0/ | https://incompetech.com/music/royalty-free/ |
| **MusicNet** | John Thickstun, Zaid Harchaoui, Sham M. Kakade | CC BY 4.0 — https://creativecommons.org/licenses/by/4.0/ | https://zenodo.org/records/5120004 |
| **WaivOps EDM-HSE** | WaivOps contributors | CC BY 4.0 — https://creativecommons.org/licenses/by/4.0/ | https://zenodo.org/records/13769544 |
| **Groove MIDI Dataset v1.0.0** | Jon Gillick, Adam Roberts, Jesse Engel, Douglas Eck, David Bamman (Google Magenta) | CC BY 4.0 — https://creativecommons.org/licenses/by/4.0/ | https://magenta.tensorflow.org/datasets/groove |
| **GuitarSet** | Qingyang Xi, Rachel M. Bittner, Johan Pauwels, Xuzhou Ye, Juan P. Bello (NYU MARL) | CC BY 4.0 — https://creativecommons.org/licenses/by/4.0/ | https://zenodo.org/records/3371780 |
| **MUSAN (Music Subset, Non-Vocal CC BY / PD Only)** | David Snyder, Guoguo Chen, Daniel Povey (filtered to `vocals=N` and non-SA/NC/ND tracks) | CC BY 4.0 / Public Domain — https://creativecommons.org/licenses/by/4.0/ | https://www.openslr.org/17 |
| **NSynth (Non-Vocal Instruments Only)** | Jesse Engel et al., Google Magenta | CC BY 4.0 — https://creativecommons.org/licenses/by/4.0/ | https://magenta.tensorflow.org/datasets/nsynth |
| **RIRS_NOISES (Room Impulse Responses Only)** | Tom Ko, Vijayaditya Peddinti, Daniel Povey, Michael L. Seltzer, Sanjeev Khudanpur | Apache License 2.0 — https://www.apache.org/licenses/LICENSE-2.0 | https://www.openslr.org/28 |

---

## 3. Apache License, Version 2.0 (for RIRS_NOISES & Bundled Apache-2.0 Components)

```text
                                 Apache License
                           Version 2.0, January 2004
                        http://www.apache.org/licenses/

   TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION

   1. Definitions.

      "License" shall mean the terms and conditions for use, reproduction,
      and distribution as defined by Sections 1 through 9 of this document.

      "Licensor" shall mean the copyright owner or entity authorized by
      the copyright owner that is granting the License.

      "Legal Entity" shall mean the union of the acting entity and all
      other entities that control, are controlled by, or are under common
      control with that entity. For the purposes of this definition,
      "control" means (i) the power, direct or indirect, to cause the
      direction or management of such entity, whether by contract or
      otherwise, or (ii) ownership of fifty percent (50%) or more of the
      outstanding shares, or (iii) beneficial ownership of such entity.

      "You" (or "Your") shall mean an individual or Legal Entity
      exercising permissions granted by this License.

      "Source" form shall mean the preferred form for making modifications,
      including but not limited to software source code, documentation
      source, and configuration files.

      "Object" form shall mean any form resulting from mechanical
      transformation or translation of a Source form, including but
      not limited to compiled object code, generated documentation,
      and conversions to other media types.

      "Work" shall mean the work of authorship, whether in Source or
      Object form, made available under the License, as indicated by a
      copyright notice that is included in or attached to the work.

      "Derivative Works" shall mean any work, whether in Source or Object
      form, that is based on (or derived from) the Work and for which the
      editorial revisions, annotations, elaborations, or other modifications
      represent, as a whole, an original work of authorship.

      "Contribution" shall mean any work of authorship, including
      the original version of the Work and any modifications or additions
      to that Work or Derivative Works thereof, that is intentionally
      submitted to Licensor for inclusion in the Work by the copyright owner
      or by an individual or Legal Entity authorized to submit on behalf of
      the copyright owner.

      "Contributor" shall mean Licensor and any individual or Legal Entity
      on behalf of whom a Contribution has been received by Licensor and
      subsequently incorporated within the Work.

   2. Grant of Copyright License. Subject to the terms and conditions of
      this License, each Contributor hereby grants to You a perpetual,
      worldwide, non-exclusive, no-charge, royalty-free, irrevocable
      copyright license to reproduce, prepare Derivative Works of,
      publicly display, publicly perform, sublicense, and distribute the
      Work and such Derivative Works in Source or Object form.

   3. Grant of Patent License. Subject to the terms and conditions of
      this License, each Contributor hereby grants to You a perpetual,
      worldwide, non-exclusive, no-charge, royalty-free, irrevocable
      (except as stated in this section) patent license to make, have made,
      use, offer to sell, sell, import, and otherwise transfer the Work.

   4. Redistribution. You may reproduce and distribute copies of the
      Work or Derivative Works thereof in any medium, with or without
      modifications, and in Source or Object form, provided that You
      meet the following conditions:

      (a) You must give any other recipients of the Work or
          Derivative Works a copy of this License; and

      (b) You must cause any modified files to carry prominent notices
          stating that You changed the files; and

      (c) You must retain, in the Source form of any Derivative Works
          that You distribute, all copyright, patent, trademark, and
          attribution notices from the Source form of the Work; and

      (d) If the Work includes a "NOTICE" text file as part of its
          distribution, then any Derivative Works that You distribute must
          include a readable copy of the attribution notices contained
          within such NOTICE file.

   5. Submission of Contributions. Unless You explicitly state otherwise,
      any Contribution intentionally submitted for inclusion in the Work
      by You to the Licensor shall be under the terms and conditions of
      this License, without any additional terms or conditions.

   6. Trademarks. This License does not grant permission to use the trade
      names, trademarks, service marks, or product names of the Licensor.

   7. Disclaimer of Warranty. Unless required by applicable law or
      agreed to in writing, Licensor provides the Work on an "AS IS" BASIS,
      WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or
      implied, including, without limitation, any warranties or conditions
      of TITLE, NON-INFRINGEMENT, MERCHANTABILITY, or FITNESS FOR A
      PARTICULAR PURPOSE.

   8. Limitation of Liability. In no event and under no legal theory,
      whether in tort (including negligence), contract, or otherwise,
      unless required by applicable law, shall any Contributor be liable to
      You for damages, including any direct, indirect, special, incidental,
      or consequential damages of any character arising as a result of this
      License or out of the use or inability to use the Work.

   9. Accepting Warranty or Additional Liability. While redistributing
      the Work or Derivative Works thereof, You may choose to offer,
      and charge a fee for, acceptance of support, warranty, indemnity,
      or other liability obligations and/or rights consistent with this
      License.
```
