# The fork

How this fork (`datend3nker/OpenVitals-Wearos`) tests changes before they go to
[Hale-MTU/OpenVitals](https://github.com/Hale-MTU/OpenVitals). This file and the fork's
workflow exist only here. The forks of OpenWatch, health-calculations and OpenLink run the same
way.

## Branches

- `review` is the fork's default branch: upstream's `main` with the branches under test merged
  in. Nothing is developed on it. `main` follows upstream's `main` and nothing else.
- A change is a branch from upstream's `main`, as for any upstream PR. It reaches `review`
  through a pull request into `review`, never straight.
- Upstream's `main` comes into `review` by a merge (`git merge upstream/main`), not a rebase.
- The submodules come from the forks' own `review` branches:
  [datend3nker/OpenLink](https://github.com/datend3nker/OpenLink) and
  [datend3nker/health-calculations](https://github.com/datend3nker/health-calculations).
  `submodule-pointers` (verify) holds each pointer to a commit on that `review`; a change that
  needs a library change lands it in the library fork's `review` first.
- A branch that goes upstream keeps upstream's `.gitmodules` and a pointer upstream has; when it
  needs the fork's pointer, a `review-in/<branch>` branch merges it into `review` and moves the
  pointer there.

## A change, start to end

1. Branch from `upstream/main`, push to the fork, open a PR into `review`. The template holds
   the test checklist; label it `needs-testing`, and `fork-only` if it never goes upstream.
   An upstream PR opened before testing stays a draft.
2. `verify` runs on the PR. Merge it when green.
3. The merge into `review` builds a release, `fork-N`, a GitHub prerelease with the app. Its
   notes list the PRs merged since the last one.
4. Install it (`adb install -r`), test, tick the PR's checklist and write the release into it.
   When it is all ticked: label `tested` instead of `needs-testing`.
5. Open the upstream PR from the same branch (or mark its draft ready), unless it is
   `fork-only`, and link it in the checklist.

What is under test: [`is:pr label:needs-testing`](https://github.com/datend3nker/OpenVitals-Wearos/pulls?q=is%3Apr+label%3Aneeds-testing).

## The release

`fork-release.yml` builds the `ci` type: `tech.mmarca.openvitals.ci`, `-ci` after the version
name, beside the Play app and the debug build. It is signed with the fork's debug key, the
`FORK_DEBUG_KEYSTORE_B64` secret (`base64 -w0 ~/.android/debug.keystore | gh secret set
FORK_DEBUG_KEYSTORE_B64`), so a release installs over the last one and over a local ci build.
Upstream's `release`, `wiki` and `weblate-pr` workflows do not run on the fork.
