# CP46 one-CPU startup study

The earlier serial runs reported a large delay, including on warm starts. We kept the original measurements, repeated them with Java Flight Recorder and ran three sets of synchronized comparisons. Each build used its original JARs throughout the study. The results describe specific fixtures and hardware.

## Matched results

**Startup evidence only. CP46 is a candidate.** The tests do not show a repeatable 30–40 second CP46 penalty. They do show material launch variability and smaller residual differences. All four medians were between +0.445 and +2.530 seconds. Each set of six mixed pairs included both a slower and a faster CP46 run. The study retains every completed pair. We kept the tested binaries and the existing safety limits. There is no general speedup claim.

* The original warm Fabric difference was +32.652 s. With launch order reversed on one CPU, CP46 reached Geyser 15.943 s earlier on the warm boot and 24.321 s earlier cold. Both builds reused every warm archive. Across simultaneous warm Fabric pairs, B minus A ranged from −3.188 to +3.899 s.
* Linux recorded substantial differences in host scheduling between the serial launches. Over the whole reversed cold Fabric process, CP46 took 23.996 s less wall time, with 17.470 s less CPU steal. The corresponding NeoForge cold differences were +33.663 s wall and +18.220 s steal. The remaining time includes differences in busy and idle time. These numbers explain part of the variation in the repeated process measurements. They are not estimates of steal in the original series.
* The slowest warm NeoForge pair differed by +34.937 s at Geyser readiness, including +22.003 s already present at the compact marker. The observer then took 7.754 s longer between readiness and success. In the cold Fabric pair at +21.886 s, the same post-readiness interval was 8.020 s longer. The delay spanned multiple parts of the program.
* Reversing assignments with CPU accounting changed direction again. In one monitored cold NeoForge pair CP46 was 21.855 s faster at Geyser readiness and already 27.782 s faster when Minecraft logged loaded advancements. In that pair the change in steal time was only −1.610 s. The fixed-work samples do not consistently track the faster side. Host scheduling alone cannot explain every difference.
* No evidence points to a repeated warm conversion or a specific new hot method large enough to explain the original delay. The observed wall time includes work before pack processing, shared registry initialization, JVM compilation, scheduling and game startup. A smaller CP46 cost remains possible. Keep CP45 available for comparison, especially when adding content near the batch limit.

Each value below compares public CP45 (A) with CP46 (B) running at the same time on separate CPU slots. Within each loader and phase there are six cross-build pairs, three in each CPU order. Positive differences mean B was slower. The final column shows four same-build controls (AA, BB, monitored AA, monitored BB) in CPU 1 minus CPU 0 order. Units are seconds.

| Fixture | Mean A | Mean B | Mean B − A | Median B − A | Range of paired differences | Mean B − A after marker | A/A and B/B controls |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Fabric cold | 177.763 | 181.936 | +4.173 | +2.530 | -3.279 to +21.886 | +3.754 | -1.978 / -2.600 / +6.630 / +0.588 |
| Fabric warm | 143.283 | 144.490 | +1.207 | +1.754 | -3.188 to +3.899 | +1.122 | +1.615 / -3.372 / +1.053 / -0.179 |
| NeoForge cold | 182.076 | 177.775 | -4.300 | +0.445 | -21.855 to +3.316 | +1.724 | +15.583 / +0.673 / -3.857 / -0.641 |
| NeoForge warm | 152.982 | 160.332 | +7.350 | +1.389 | -0.687 to +34.937 | +2.110 | -11.764 / -3.854 / +3.431 / -2.751 |

These 80 boots ran 400 scripted post-authentication protocol sessions and 91,800 checks, separate from the functional tests. The largest Java-ready to first-observed-tick interval in the paired set was 46.017 s. That interval includes scheduling and Geyser initialization. It is not the watchdog's tick duration. The smallest packet margin was 690,119 bytes.

## Original serial observations

The order in these tables is always CP45 then CP46 regardless of the actual launch order. The compact marker is the log message in `PackManager.initialize` after `initializeModLookups`. It includes startup of the loader, early mod code and the initial registry walk. It precedes pack fingerprinting, model preparation and conversion. The last two columns partition each difference at this marker.

| Loader | Series | Phase | A ready | B ready | B − A | Through marker | After marker |
| --- | --- | --- | ---: | ---: | ---: | ---: | ---: |
| Fabric | 04 | cold | 198.680 | 210.514 | +11.834 | +8.466 | +3.368 |
| Fabric | 04 | warm | 168.438 | 196.125 | +27.687 | +27.047 | +0.640 |
| Fabric | 05 | cold | 219.040 | 255.770 | +36.730 | +6.773 | +29.957 |
| Fabric | 05 | warm | 178.942 | 211.594 | +32.652 | +14.993 | +17.659 |
| Fabric | 06 | cold | 247.517 | 287.229 | +39.712 | +13.940 | +25.772 |
| Fabric | 06 | warm | 213.572 | 234.169 | +20.597 | +7.755 | +12.842 |
| NeoForge | 04 | cold | 261.439 | 254.066 | -7.373 | -32.060 | +24.687 |
| NeoForge | 04 | warm | 183.856 | 206.705 | +22.849 | +4.694 | +18.155 |
| NeoForge | 05 | cold | 212.349 | 252.124 | +39.775 | +9.516 | +30.259 |
| NeoForge | 05 | warm | 198.928 | 200.921 | +1.993 | +2.961 | -0.968 |
| NeoForge | 06 | cold | 172.159 | 199.944 | +27.785 | +14.174 | +13.611 |
| NeoForge | 06 | warm | 151.760 | 175.371 | +23.611 | +7.197 | +16.414 |
| Fabric | 10 | cold | 216.530 | 192.209 | -24.321 | -8.142 | -16.179 |
| Fabric | 10 | warm | 171.451 | 155.508 | -15.943 | -9.114 | -6.829 |
| NeoForge | 10 | cold | 162.682 | 195.860 | +33.178 | +23.858 | +9.320 |
| NeoForge | 10 | warm | 141.791 | 128.803 | -12.988 | -9.865 | -3.123 |

Series 04 overlapped other activity. Series 05 ran one test server at a time with no other Java build or server. Series 06 added JFR to a new set of serial trials. Profiling adds overhead, and the serial starts happened minutes apart. A single pair cannot separate build effects from changes in available execution speed.

### Isolated repeat

Series 10 reversed the launch order of series 05. Fabric ran CP45 first. NeoForge ran CP46 first. Each ran cold then warm before switching builds. All eight boots used CPU 0, the original observers and no concurrent Java build or second JVM. The fixed-work columns give mean process CPU seconds for three short zlib tests on the same CPU immediately before and after each launch. These tests ran outside the timed intervals. The full invocation includes the observer and shutdown. CPU covers user and system time. Throttling refers to the host control group. All values are in seconds.

| Fixture | Build | Ready | Full wall | Process CPU | Busy | Steal | Throttled | Fixed work before / after |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Fabric cold | CP45 | 216.530 | 236.557 | 230.527 | 166.900 | 65.410 | 0.000 | 0.408 / 0.209 |
| Fabric cold | CP46 | 192.209 | 212.561 | 208.293 | 161.420 | 47.940 | 0.000 | 0.153 / 0.195 |
| Fabric warm | CP45 | 171.451 | 192.845 | 186.853 | 139.230 | 48.910 | 0.000 | 0.217 / 0.168 |
| Fabric warm | CP46 | 155.508 | 175.979 | 170.087 | 127.300 | 43.690 | 0.000 | 0.337 / 0.171 |
| NeoForge cold | CP45 | 162.682 | 180.589 | 176.729 | 148.710 | 28.600 | 0.000 | 0.151 / 0.183 |
| NeoForge cold | CP46 | 195.860 | 214.252 | 209.270 | 163.470 | 46.820 | 0.000 | 0.294 / 0.175 |
| NeoForge warm | CP45 | 141.791 | 161.186 | 155.612 | 125.240 | 31.000 | 0.000 | 0.176 / 0.201 |
| NeoForge warm | CP46 | 128.803 | 146.213 | 140.362 | 120.010 | 21.070 | 0.000 | 0.153 / 0.142 |

Busy and steal are the virtual CPU 0 deltas from Linux `/proc/stat`. Process CPU and these processor counters use different accounting and can overlap. Do not add them. Throttling by the guest and scheduling delays at the hypervisor are separate. [Isolated measurements and fixed-work recipe](cp46-isolated.json). These short fixed-work measurements describe the edges of a trial. They cannot reconstruct execution speed during the full run.

## Where time went

The extra time in series 05 was distributed across startup stages. In the original warm Fabric case, CP46 had already taken 25.607 more seconds by Java readiness, before Geyser started. There was no cold conversion to repeat. The table splits **CP46 minus CP45 seconds** at the observed boundaries. Durations describe intervals, so they include work by all threads on that core.

| Fixture | Series | Launch to compact | Compact to Java ready | Java ready to Geyser start | Geyser start to ready | Total |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| Fabric cold | 05 | +6.773 | +9.553 | +0.194 | +20.210 | +36.730 |
| Fabric warm | 05 | +14.993 | +10.614 | +0.084 | +6.961 | +32.652 |
| Fabric cold | 06 | +13.940 | +15.016 | +3.641 | +7.115 | +39.712 |
| Fabric warm | 06 | +7.755 | +7.258 | -0.094 | +5.678 | +20.597 |
| NeoForge cold | 05 | +9.516 | +21.391 | +0.200 | +8.668 | +39.775 |
| NeoForge warm | 05 | +2.961 | +1.092 | -1.079 | -0.981 | +1.993 |
| NeoForge cold | 06 | +14.174 | +9.747 | -0.085 | +3.949 | +27.785 |
| NeoForge warm | 06 | +7.197 | +7.794 | -0.080 | +8.700 | +23.611 |
| Fabric cold | 10 | -8.142 | -7.861 | -0.546 | -7.772 | -24.321 |
| Fabric warm | 10 | -9.114 | -2.632 | -0.215 | -3.982 | -15.943 |
| NeoForge cold | 10 | +23.858 | +5.612 | +0.566 | +3.142 | +33.178 |
| NeoForge warm | 10 | -9.865 | +1.381 | -0.017 | -4.487 | -12.988 |

The following values are CP45 / CP46. Sampling counts are inclusive. The block palette is a subset of registry work. GC pauses and weighted allocation estimates span the whole process, including the probe and shutdown.

| Fixture | Sampled allocation GB | GC pause s | Compilation jobs | Preparation samples | Conversion samples | Block palette samples | Registry samples |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Fabric cold | 24.025 / 23.960 | 32.668 / 33.433 | 28,808 / 29,065 | 1184 / 1426 | 728 / 730 | 517 / 638 | 921 / 1135 |
| Fabric warm | 16.119 / 16.155 | 24.334 / 27.758 | 25,625 / 25,291 | 1056 / 1191 | 0 / 0 | 628 / 725 | 995 / 1066 |
| NeoForge cold | 42.013 / 42.053 | 23.863 / 23.288 | 28,705 / 28,551 | 695 / 816 | 476 / 560 | 386 / 440 | 621 / 702 |
| NeoForge warm | 33.667 / 33.663 | 20.519 / 21.193 | 24,946 / 25,197 | 799 / 895 | 0 / 0 | 382 / 525 | 587 / 777 |

* Warm launches reused every pack. The conversion worker recorded zero warm execution samples on both loaders. Registration and asset preparation still ran on every boot.
* Geyser's `BlockRegistryPopulator.registerBedrockBlocks` was the largest repeated registry cost on both builds. The initial palette index and override lookups appear in the sampled stacks. The profile includes the actual method counts, allocation weights and Geyser line numbers. A hot shared path does not establish a CP46 regression.
* The largest same-fixture difference in estimated total allocation was 0.270%. This estimate describes allocation traffic, not peak memory. Neither per-process GC pause time nor the new layer compositing samples explain an extra 30–40 seconds of conversion work.
* Timing differences were already present at the compact marker. The simultaneous comparisons test for a persistent difference under common host conditions. They cannot identify a particular historical host event, CPU frequency, or I/O delay. The simultaneous JVMs share memory bandwidth, and individual loads still vary.

## Individual pairs

A single Linux host ran two empty loopback installations. Each JVM saw one processor. The JVM heap limit was 5,400 MiB with `-XX:TieredStopAtLevel=4 -XX:CICompilerCount=2` on JDK 25. Each variant reused only its own cold packs. Both loaders used Geyser 2.12.2 build 1333. The Java and Geyser listeners used distinct ports. Secure profiles, online mode, the whitelist, the 60,000 ms watchdog and the 10,485,760-byte startup batch limit stayed in force.

Group 07 compares identical CP45 JARs. Groups 08 and 09 swap the JARs across CPUs. The portable series repeats the cross-build trials with the included launcher and adds an identical CP46 control. The observed series repeats AA, AB, BA and BB with CPU accounting. CPU order names the builds assigned to 0 and 1. The display columns reorder mixed pairs as CP45 then CP46. Same-build results use CPU order. Differences are right minus left in seconds.

| Loader | Group | CPU order | Phase | Display | Left ready | Right ready | Difference | Through marker | After marker |
| --- | --- | --- | --- | --- | ---: | ---: | ---: | ---: | ---: |
| Fabric | 07 | AA | cold | A/A | 188.677 | 186.699 | -1.978 | -1.095 | -0.883 |
| Fabric | 07 | AA | warm | A/A | 153.110 | 154.725 | +1.615 | +0.655 | +0.960 |
| Fabric | 08 | AB | cold | A/B | 186.633 | 183.936 | -2.697 | -0.642 | -2.055 |
| Fabric | 08 | AB | warm | A/B | 150.843 | 150.504 | -0.339 | -1.600 | +1.261 |
| Fabric | 09 | BA | cold | A/B | 172.055 | 173.563 | +1.508 | -1.690 | +3.198 |
| Fabric | 09 | BA | warm | A/B | 143.958 | 144.823 | +0.865 | +1.002 | -0.137 |
| Fabric | portable-AB | AB | cold | A/B | 178.940 | 183.007 | +4.067 | +0.384 | +3.683 |
| Fabric | portable-AB | AB | warm | A/B | 141.216 | 144.576 | +3.360 | +0.378 | +2.982 |
| Fabric | portable-BA | BA | cold | A/B | 183.019 | 204.905 | +21.886 | +3.721 | +18.165 |
| Fabric | portable-BA | BA | warm | A/B | 143.905 | 140.717 | -3.188 | -0.837 | -2.351 |
| Fabric | portable-BB | BB | cold | B/B | 176.748 | 174.148 | -2.600 | -3.632 | +1.032 |
| Fabric | portable-BB | BB | warm | B/B | 148.808 | 145.436 | -3.372 | -2.209 | -1.163 |
| Fabric | observed-AA | AA | cold | A/A | 163.152 | 169.782 | +6.630 | -0.990 | +7.620 |
| Fabric | observed-AA | AA | warm | A/A | 148.021 | 149.074 | +1.053 | +0.301 | +0.752 |
| Fabric | observed-AB | AB | cold | A/B | 181.012 | 177.733 | -3.279 | -1.772 | -1.507 |
| Fabric | observed-AB | AB | warm | A/B | 137.550 | 141.449 | +3.899 | +0.438 | +3.461 |
| Fabric | observed-BA | BA | cold | A/B | 164.921 | 168.473 | +3.552 | +2.509 | +1.043 |
| Fabric | observed-BA | BA | warm | A/B | 142.228 | 144.871 | +2.643 | +1.127 | +1.516 |
| Fabric | observed-BB | BB | cold | B/B | 188.992 | 189.580 | +0.588 | -1.991 | +2.579 |
| Fabric | observed-BB | BB | warm | B/B | 137.980 | 137.801 | -0.179 | +0.907 | -1.086 |
| NeoForge | 07 | AA | cold | A/A | 175.462 | 191.045 | +15.583 | +14.698 | +0.885 |
| NeoForge | 07 | AA | warm | A/A | 164.316 | 152.552 | -11.764 | -12.697 | +0.933 |
| NeoForge | 08 | BA | cold | A/B | 181.354 | 184.184 | +2.830 | +2.262 | +0.568 |
| NeoForge | 08 | BA | warm | A/B | 150.630 | 156.784 | +6.154 | +1.721 | +4.433 |
| NeoForge | 09 | AB | cold | A/B | 177.466 | 180.782 | +3.316 | +1.621 | +1.695 |
| NeoForge | 09 | AB | warm | A/B | 147.372 | 148.955 | +1.583 | +4.660 | -3.077 |
| NeoForge | portable-AB | AB | cold | A/B | 187.621 | 186.582 | -1.039 | -3.704 | +2.665 |
| NeoForge | portable-AB | AB | warm | A/B | 179.714 | 214.651 | +34.937 | +22.003 | +12.934 |
| NeoForge | portable-BA | BA | cold | A/B | 180.071 | 181.999 | +1.928 | +3.784 | -1.856 |
| NeoForge | portable-BA | BA | warm | A/B | 166.803 | 167.999 | +1.196 | +0.996 | +0.200 |
| NeoForge | portable-BB | BB | cold | B/B | 213.511 | 214.184 | +0.673 | +1.316 | -0.643 |
| NeoForge | portable-BB | BB | warm | B/B | 174.205 | 170.351 | -3.854 | -1.182 | -2.672 |
| NeoForge | observed-AA | AA | cold | A/A | 172.307 | 168.450 | -3.857 | -0.614 | -3.243 |
| NeoForge | observed-AA | AA | warm | A/A | 148.913 | 152.344 | +3.431 | -1.144 | +4.575 |
| NeoForge | observed-AB | AB | cold | A/B | 193.205 | 171.350 | -21.855 | -28.209 | +6.354 |
| NeoForge | observed-AB | AB | warm | A/B | 138.701 | 139.619 | +0.918 | +2.025 | -1.107 |
| NeoForge | observed-BA | BA | cold | A/B | 172.738 | 161.756 | -10.982 | -11.900 | +0.918 |
| NeoForge | observed-BA | BA | warm | A/B | 134.670 | 133.983 | -0.687 | +0.037 | -0.724 |
| NeoForge | observed-BB | BB | cold | B/B | 178.493 | 177.852 | -0.641 | +1.550 | -2.191 |
| NeoForge | observed-BB | BB | warm | B/B | 147.823 | 145.072 | -2.751 | +2.157 | -4.908 |

### CPU accounting for the observed series

The same launcher read Linux per-CPU tick counters at each marker in this additional set. The table uses the same left and right order as above. Times run from launch to Geyser readiness. Busy includes all tasks scheduled on that virtual CPU. Idle includes I/O wait. Steal is time the virtual CPU waited for the host to schedule it. These are sampled kernel counters with finite resolution. They may differ from wall time. They are unavailable for the earlier historical trials.

| Fixture | CPU order | Wall difference | Busy difference | Idle difference | Steal left / right | Steal difference |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| Fabric cold | AA | +6.630 | +5.780 | +0.260 | 2.990 / 3.630 | +0.640 |
| Fabric warm | AA | +1.053 | +0.990 | -0.010 | 3.860 / 3.930 | +0.070 |
| Fabric cold | AB | -3.279 | -3.090 | +0.150 | 4.650 / 4.330 | -0.320 |
| Fabric warm | AB | +3.899 | +3.610 | +0.060 | 3.730 / 3.980 | +0.250 |
| Fabric cold | BA | +3.552 | +2.990 | +0.280 | 3.590 / 3.840 | +0.250 |
| Fabric warm | BA | +2.643 | +2.050 | +0.130 | 3.280 / 3.760 | +0.480 |
| Fabric cold | BB | +0.588 | +0.470 | -0.040 | 8.330 / 8.510 | +0.180 |
| Fabric warm | BB | -0.179 | -0.070 | +0.050 | 3.070 / 2.930 | -0.140 |
| NeoForge cold | AA | -3.857 | -3.700 | -0.060 | 2.980 / 2.860 | -0.120 |
| NeoForge warm | AA | +3.431 | +2.870 | +0.090 | 2.090 / 2.560 | +0.470 |
| NeoForge cold | AB | -21.855 | -21.020 | +0.790 | 5.120 / 3.510 | -1.610 |
| NeoForge warm | AB | +0.918 | +1.100 | -0.260 | 3.140 / 3.210 | +0.070 |
| NeoForge cold | BA | -10.982 | -10.790 | +0.140 | 4.160 / 3.850 | -0.310 |
| NeoForge warm | BA | -0.687 | -0.770 | +0.170 | 3.150 / 3.030 | -0.120 |
| NeoForge cold | BB | -0.641 | -0.700 | -0.050 | 4.620 / 4.690 | +0.070 |
| NeoForge warm | BB | -2.751 | -2.250 | -0.120 | 3.630 / 3.270 | -0.360 |

### Fixed work on the same CPU

The observed trials also timed a fixed zlib task every five seconds on the same CPU as each server. Rows retain the same ordering. The first two numeric columns are wall-clock differences in seconds. The earlier marker is Minecraft reporting loaded advancements before the compact block log. The next two columns are the left and right thread CPU times in milliseconds for the same compression and decompression. Slower fixed work can indicate lower effective throughput even while a server is continuously scheduled. A change in the median is not a direct measure of CPU frequency.

| Fixture | CPU order | Difference at ready | Difference at advancements | Median task ms | Mean task ms | Samples |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| Fabric cold | AA | +6.630 | -0.884 | 13.579 / 13.555 | 13.569 / 13.809 | 33 / 34 |
| Fabric warm | AA | +1.053 | +0.248 | 14.080 / 13.987 | 14.049 / 14.230 | 30 / 30 |
| Fabric cold | AB | -3.279 | -1.221 | 13.647 / 13.739 | 16.113 / 14.809 | 36 / 36 |
| Fabric warm | AB | +3.899 | +0.515 | 13.378 / 13.400 | 17.075 / 16.721 | 28 / 28 |
| Fabric cold | BA | +3.552 | +2.197 | 13.486 / 13.428 | 13.694 / 13.964 | 33 / 34 |
| Fabric warm | BA | +2.643 | +1.265 | 14.084 / 13.966 | 19.473 / 19.056 | 29 / 29 |
| Fabric cold | BB | +0.588 | -1.646 | 14.089 / 14.013 | 15.197 / 14.965 | 38 / 38 |
| Fabric warm | BB | -0.179 | +1.262 | 13.640 / 13.554 | 14.007 / 13.955 | 28 / 28 |
| NeoForge cold | AA | -3.857 | +0.046 | 13.655 / 13.617 | 13.794 / 13.667 | 35 / 34 |
| NeoForge warm | AA | +3.431 | -1.036 | 13.550 / 13.440 | 19.631 / 18.786 | 30 / 31 |
| NeoForge cold | AB | -21.855 | -27.782 | 13.451 / 13.563 | 13.925 / 13.773 | 39 / 34 |
| NeoForge warm | AB | +0.918 | +1.619 | 13.288 / 13.505 | 15.366 / 15.512 | 28 / 28 |
| NeoForge cold | BA | -10.982 | -11.614 | 13.390 / 13.301 | 14.985 / 15.459 | 35 / 32 |
| NeoForge warm | BA | -0.687 | +0.217 | 13.338 / 13.344 | 13.789 / 13.696 | 27 / 27 |
| NeoForge cold | BB | -0.641 | +0.997 | 13.536 / 13.704 | 18.701 / 17.720 | 36 / 36 |
| NeoForge warm | BB | -2.751 | +2.277 | 13.868 / 14.065 | 18.128 / 20.427 | 30 / 29 |

The completed fixed tasks consumed 0.273% to 0.408% of one CPU over the respective readiness intervals, excluding setup and scheduling. No correction was applied to any wall time. These measurements supplement the ordinary pairs and serial trials.

## Reproduction

The [source with the tested launcher](https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/93d0db5db2fc616c092014a75202b5d97ff1bfd1/paired-lab/Hydraulic-CP46-measurement-source.zip) includes `integration/PAIRED-STARTUP.md`, the probe, the build checks and the earlier test data. The [paired record](cp46-paired.json) has raw numeric observations and per-protocol batch sizes. The [summary](cp46-startup-summary.json) counts only the 80 simultaneous starts. [JFR and original serial tables](cp46-profiles.json) use separate trials. The 8 reversed serial runs are in [the isolated report](cp46-isolated.json).

This snapshot precedes the final inventory rerun and release decision. No release tag or retail device verification is implied. See [project releases](https://github.com/maxhurst131/Hydraulic-Crossplay/releases) for verified checkpoints.
