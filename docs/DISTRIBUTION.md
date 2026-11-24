# Source and binary distribution

GCamPatch is a GPL-3.0-only derivative. Keep [LICENSE](../LICENSE) and [NOTICE](../NOTICE) with redistributions, preserve upstream notices, and document modifications and their dates. The source checkout contains the module implementation, build scripts and dependency versions. Proprietary stock Camera APKs and extracted assets are kept outside the repository.

Before distributing a module APK, provide the exact Corresponding Source for that build as required by GPLv3, including the scripts needed to build and install it, with applicable license texts and dependency notices.

The APK packages DexKit's LGPLv3 native Core. Include its license notice and the exact library source, including any changes. Provide a way for recipients to use a modified DexKit library with the module under LGPLv3 section 4. If using the rebuild option, include the source and materials needed to rebuild and repackage the module with a replacement DexKit library, plus Installation Information where applicable. The DexKit Java layer and other Apache-licensed components retain their license and notice terms. [DexKit 2.3.0 source](https://github.com/LuckyPray/DexKit/tree/2.3.0) · [Bundled license texts](../LICENSES)

CI builds the APK for verification. Binary publication needs its matching source and distribution materials.
