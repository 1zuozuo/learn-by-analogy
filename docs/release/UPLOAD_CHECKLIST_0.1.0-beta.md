# Historical archive: Upload checklist — 0.1.0-beta

This checklist is retained solely for historical context. Do not use it to upload the current successor: the public `v0.1.0-beta` tag and prerelease already exist and must remain unchanged.

## A. Local pre-upload gate

- [ ] `git status --short` is clean and the final release-preparation commit is recorded.
- [ ] Record existing local tags. Do not create, move, or recreate a tag unless separately authorized; the pre-existing `v0.1.0-beta` tag requires review before any publication action.
- [ ] `learnbyanalogy-0.1.0-beta.jar` is the only active upload candidate.
- [ ] JAR size is `307806` bytes and SHA-256 is `3C94A4338A0E744CB2238584F4DB8818806DD1014812A50C7CB59ACAF9957433`.
- [ ] Accepted artifact and stale-release backup are retained locally.

## B. GitHub

- [ ] Push the reviewed source commit only after separate authorization.
- [ ] Create tag `v0.1.0-beta` only after separate authorization.
- [ ] Create the GitHub Release as Beta and use [github_release_0.1.0-beta.md](github_release_0.1.0-beta.md).
- [ ] Attach only `learnbyanalogy-0.1.0-beta.jar` and verify the published checksum.

## C. Modrinth

- [ ] Use the Beta channel, Minecraft 1.20.1, Forge, and client-and-server environment.
- [ ] Set MineColonies and BlockUI required where supported; mark JEI optional/recommended.
- [ ] Do not add JER or JEI Integration as dependencies.
- [ ] Confirm the description says matching client/server JARs are required and JEI is optional for dedicated-server startup.
- [ ] Resolve `USER_PLATFORM_INPUT_REQUIRED` issue-tracker information before submission.

## D. CurseForge

- [ ] Use Beta, Minecraft 1.20.1, Forge, and client-and-server compatibility.
- [ ] Set MineColonies/BlockUI relations and JEI optional recommendation as supported by the relation UI.
- [ ] Use [curseforge_version_0.1.0-beta.md](curseforge_version_0.1.0-beta.md) for the release text.

## E. Post-upload verification

- [ ] Download the artifact from each platform and compare SHA-256 with the accepted value.
- [ ] Confirm all public descriptions say client + server, matching protocol, and JEI optional.
- [ ] Confirm no public text claims all Forge 47.x versions or the complete production modpack were dedicated-server tested.

## F. Rollback

- [ ] Retain the accepted local artifact and stale-release backup.
- [ ] If publication must be withdrawn, use the platform's withdrawal/unpublish control and document the reason.
- [ ] For local rollback, stop Minecraft/server cleanly and restore a previously verified JAR; never leave duplicate LBA JARs in `mods`.
