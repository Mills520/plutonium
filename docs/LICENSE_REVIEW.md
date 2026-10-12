# Initial upstream license review

Reviewed October 11, 2026. **Repository-level optimization screening only: no upstream optimization implementation has been imported and no file-level optimization import is approved by this document.** Build scaffold and wrapper provenance are separately recorded in [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md). A license grants permission subject to its terms; public source availability alone does not grant unrestricted reuse. Licenses and exceptions can vary by revision and by file.

| Candidate | Checked license information | Initial reuse decision |
| --- | --- | --- |
| Lithium | LGPL version 3, default branch `develop`, `LICENSE.md` | Candidate for compatible source integration after file/revision review |
| Krypton | LGPL version 3, default branch `master`, `LICENSE` | Candidate; also audit native and other dependencies |
| FerriteCore | MIT, default branch `26.1`, `LICENSE` | Candidate; preserve copyright and license notices; porting to 26.3 still needs review |
| C2ME | Default branch `dev/26.3.0`: generally MIT, with `c2me-opts-accel-opencl/` explicitly All Rights Reserved | Consider only MIT-covered code; exclude restricted directory and audit transitive dependencies |
| VulkanMod | LGPL version 3, checked `dev/LICENSE` | Possible later renderer source candidate; do not assume compatibility with 26.3 or copy the renderer wholesale |
| Sodium | Current `dev/LICENSE.md` uses PolyForm Shield 1.0.0, with a noncompete restriction | Exclude current licensed implementation from copying into Plutonium; independent implementation or separately verified permission/historical licensing would require a distinct review |

Sodium's license restricts products competing with the covered software, including free products. Given Plutonium's intended renderer role, treating it as a potentially competing product is our planning judgment. A different rendering backend or attribution alone does not remove the restriction. An older revision with a different license is not approved here; its exact content, notices, and provenance would need separate examination.

LGPL source can be reused under its terms. Preserve covered-source licensing, copyright and change notices, provide required source/build material when distributing binaries, and include applicable LGPL/GPL texts. A single JAR does not automatically satisfy every distribution obligation. MIT-covered code retains its original notices. Original Plutonium code uses LGPL-3.0-only; future imported portions retain their applicable terms. A project license is not blanket permission to import unrelated code.

## Recorded license-file identities

The GitHub contents API returned these blob SHAs. These identify license-file content, **not source revision pins**. Before an import, record an actual upstream commit SHA as well.

| File | License blob SHA |
| --- | --- |
| Lithium `LICENSE.md` | `0a041280bd00a9d068f503b8ee7ce35214bd24a1` |
| Krypton `LICENSE` | `0a041280bd00a9d068f503b8ee7ce35214bd24a1` |
| FerriteCore `LICENSE` | `bde7fc3cdb90c343323b9a1405850d10d5e1d34b` |
| C2ME `LICENSE.md` | `8b5472a6f6c400b1610a1375d663ab1638c1fe91` |

## Import record required for each adaptation

Record repository URL, exact upstream commit, upstream path(s), local path(s), license identifier and full text, per-file copyright notices, dependency licenses, description/date of changes, and maintenance owner. Include shipped native binaries/shaders/assets and their notices in the review. Preserve upstream attribution in source and release notices. Avoid presenting imported work as wholly original or implying upstream endorsement.

## Sources read

- [Lithium license](https://github.com/CaffeineMC/lithium/blob/develop/LICENSE.md) and [project README](https://github.com/CaffeineMC/lithium)
- [Krypton license](https://github.com/astei/krypton/blob/master/LICENSE)
- [FerriteCore license](https://github.com/malte0811/FerriteCore/blob/26.1/LICENSE)
- [C2ME license boundaries](https://github.com/RelativityMC/C2ME-fabric/blob/dev/26.3.0/LICENSE.md)
- [VulkanMod license](https://github.com/xCollateral/VulkanMod/blob/dev/LICENSE)
- [Sodium license](https://github.com/CaffeineMC/sodium/blob/dev/LICENSE.md)

Compatibility with the target game version and actual performance are separate from license eligibility and remain unverified for these prospective imports.
