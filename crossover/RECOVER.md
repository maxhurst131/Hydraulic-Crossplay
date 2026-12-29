# CP46 candidate · first crossover

[Full source, Git bundle, original builds and profile measurements](https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/49b6a98a43229ff4a5c8da795a79ba1824d73799/profile-lab/Hydraulic-CP46-profile-recovery.zip) · [Checksums](https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/49b6a98a43229ff4a5c8da795a79ba1824d73799/profile-lab/SHA256SUMS.txt)

Candidate source `b93094641d8d0e450acb0159cdf25f3cd6271899`. Keep CP45 as the released fallback pending the additional trials. No new release is represented by this directory.

The separate `Hydraulic-CP46-original-snapshots.zip` preserves the earlier 28-boot source ZIP, the later 32-boot working tree and `primary-evidence.json` byte for byte. These historical drafts contain provisional release text. Use their code for comparison only. Follow the recovery guide in the profile kit above for building and testing.

Both distribution JARs were reproduced byte for byte from the saved source in a clean offline build with 99 JUnit tests, 371 Java smoke checks and 54 Python tests. This record covers 24 new one-CPU startup boots with 120 simulated post-authentication protocol sessions. It excludes the original 32 functional boots and all other timing trials. No retail client was used.

In paired-first.json, A is CP45 and B is CP46. Every entry contains a cold and warm launch pair. CPU order is 0 then 1. Group 07 used A on both CPUs. The other groups swapped the assignments across two fresh pairs. Times are in seconds. Read summary-first.json for the CP46 minus CP45 differences. Check the 60,000 ms watchdog setting, the 10,485,760-byte batch budget, five protocol results and warm pack hashes before interpreting timing.

Next repeat the comparison using the public paired launcher, run isolated launches in reversed serial order and repeat inventory checks on both reproduced JARs. See the [project releases](https://github.com/maxhurst131/Hydraulic-Crossplay/releases) for the latest verified work.
