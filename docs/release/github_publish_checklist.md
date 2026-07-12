# GitHub publish checklist

Recommended repository name: `learnbyanalogy` (or `learn-by-analogy`).

Before the first public commit, confirm that `.gitignore` excludes `build/`, `.gradle/`, `_tmp_forge_mdk/`, third-party jars, `logs/`, `run/`, `release/`, `docs/pm_handoff/`, local paths, and pack caches. Do not add external mod jars to the repository.

Suggested first-public-release commands (review `git status` before every commit):

```powershell
git init
git add .
git status
git commit -m "Initial public release"
git branch -M main
git remote add origin <repo-url>
git push -u origin main
```

After the repository exists, return to Modrinth and fill its `source_url` and `issues_url`.

For the GitHub release, create tag `v0.1.0-beta`, attach the final release jar, and use `CHANGELOG.md` as the changelog source.

This checklist does not create a repository or push anything.
