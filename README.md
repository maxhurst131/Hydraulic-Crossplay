# CP46 candidate recovery

[Complete rescue archive](Hydraulic-CP46-candidate-recovery.zip) · [Checksums](SHA256SUMS.txt) · [Source](https://github.com/maxhurst131/Hydraulic-Crossplay/tree/3ae5ec565cf2c0bd8ea616b3d11f4c5e0e712715)

> **Unreleased CP46 candidate.** [CP45](https://github.com/maxhurst131/Hydraulic-Crossplay/releases/tag/cp45) is the verified fallback. Large-pack startup is under investigation. The test record covers headless sessions only. No retail client has been tested here.

## Restore on a new machine

Download all files here to an empty directory and run the following in that directory. To rebuild, see the HANDOFF in the recovered source tree.

~~~sh
sha256sum -c SHA256SUMS.txt
git clone --branch recovery/cp46-candidate Hydraulic-CP36-CP46-candidate.bundle restored
git -C restored fsck --full --strict
git -C restored rev-parse HEAD
python3 -B restored/integration/evidence/verify_cp46.py --artifacts .
~~~

Expected HEAD is `3ae5ec565cf2c0bd8ea616b3d11f4c5e0e712715`. The bundle carries ten previous source tags and one untagged rescue branch. Neither the Git tree nor the backup includes game software, server worlds, raw logs or flight recordings. The two packaged Hydraulic JARs are the exact bytes used for headless tests. CP45 remains the recommended fallback.
