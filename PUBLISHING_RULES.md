# Publishing rules

**Only what people need to understand, use, develop, build and distribute Goze, or to meet its legal obligations,
belongs in this repository.** Everything else stays outside it.

These rules apply to every commit, push, pull request, merge and release, whoever or whatever prepared the change.
Nothing is released until every mandatory check has passed. Changing a rule or making an exception needs the approval
of the project owner, recorded in the pull request that needs it.

## Mandatory criteria

**Secrets and private information**

- [ ] The repository contains no real password, access key, token, certificate or signing key.
- [ ] No confidential personal or organizational information is published.
- [ ] Private development prompts and conversations are not published.
- [ ] Information about development sessions is not published.
- [ ] Nothing specific to a local working environment is published: user names, absolute paths, device serial numbers.
- [ ] No sensitive metadata is published in images, documents, archives or packages.
- [ ] No log, cache, debug or temporary file is published.
- [ ] The Git history contains no sensitive data. Deleting a file in a later commit is not enough.

**Credit**

- [ ] Development tools add no automatic attribution to commits, pull requests or files.
- [ ] Real contributors and every legally required attribution are preserved.

**Security and quality**

- [ ] Security scans pass.
- [ ] Critical and high severity security problems are fixed.
- [ ] Dependencies are reviewed.
- [ ] License compatibility is verified.
- [ ] The build succeeds.
- [ ] The tests pass.
- [ ] The documentation is up to date.
- [ ] Every language meets the [internationalization rules](INTERNATIONALIZATION_RULES.md).

**Releases**

- [ ] Every binary and package is inspected before it is published.
- [ ] New features contain no unnecessary data collection.
- [ ] Published packages match the source code they are said to come from.
- [ ] Nothing is published until all mandatory checks have passed.

## How they are checked

| When | What runs | What it covers |
|---|---|---|
| `git commit` | `.githooks/pre-commit`, `.githooks/commit-msg` | staged files and the commit message |
| `git push` | `.githooks/pre-push` | every commit being sent, then the tests |
| pull request, `main` | [.github/workflows/verify.yml](.github/workflows/verify.yml) | the full release gate, dependency review |
| before a release | `python scripts/verify-release.py` | the full release gate |
| any time | `python scripts/verify-i18n.py` | the language checks alone; every row above runs them too |

The gate reports each check as **PASS**, **FAIL**, **NOT VERIFIED** or **NOT APPLICABLE**. A check that could not run is
NOT VERIFIED and blocks the release like a failure. There is no option to skip a check.

A security advisory for a part of a dependency that Goze does not build, such as the server of llama.cpp's RPC backend
(ggml-rpc), is listed in `NOT_BUILT` in `scripts/verify-release.py` with that part. It does not block a release only
while the gate can see that the part is not built: no build file turns it on (check 7) and no native library in the
package contains its code (check 12). Otherwise it counts as serious again.

Git hooks can be bypassed, and a scan on the server runs only after the data has already left your machine. That is why
the same rules are checked in both places.

## What a machine cannot check

The author and the reviewer answer for these:

- Does the change collect, store or send anything it does not need?
- Do the documentation, the changelog and the screenshots still match the app?
- Does a translation say the same as the English text? Is a claim that somebody reviewed it true?
- Is every new image, icon, text or data set allowed to be published under a compatible license?
- Does a text give away a plan, a person or an organization that is not public?

## If something private was published anyway

1. Treat a published secret as stolen: revoke or replace it first. Removing it from the repository does not help.
2. Tell the project owner through the private channel in [SECURITY.md](SECURITY.md), not in a public issue.
3. The owner decides whether the history is rewritten. Copies in forks, clones and archives cannot be recalled.
