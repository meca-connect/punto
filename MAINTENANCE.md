# Hitch Scroll maintenance

Keep the writing surface usable offline. A model change should never require migrating ink, photos of personal notes, or a service account in CI.

## Routine checks

1. On Windows, follow [tool setup](NOTES.md) and install the emulator dependencies with `python -m pip install unicorn==2.1.4 pyelftools==0.33`. Run `python factory.py`. It copies allowed sources to a temporary workspace, runs host and model tests, compiles the Android app and probe, test-signs an APK, checks native code on both ARM architectures and verifies packaging. A successful run writes build/verification.json. The working release APK and original signing material stay in place.
2. GitHub Actions runs the same checks on main and pull requests. Manual runs also check model notices. The Monday job reads the [public retirement tables](https://developers.openai.com/api/docs/deprecations). Run `python model_watch.py` to reproduce it. A match in the affected column or unreadable tables fails the job. Review the Actions log. This checks the shipped defaults only. It cannot check account-specific access, future behavior, or custom choices.
3. On a connected, awake Nomad, run `python tests/nomad.py` for a disposable installation with synthetic scrolls and fake inference. Keep private data out of test fixtures. Test physical ink, the handwriting keyboard and lock behavior by hand when changing those paths.

## Changing models

Open Summary → More → Models to refresh the [signed-in catalog](https://developers.openai.com/siwc/token-sharing-open-source/models-and-inference). This uses the account's own access and sends no images. The app filters listed IDs, excludes explicitly text-only models and caches a successful list for up to one hour. Availability alone cannot guarantee a successful vision request.

The router returns a complete answer and chooses keep, visual or reasoning. Only the chosen specialist can receive a second copy of the same crops. Off, matching the router, an unknown route or a missing specialist keeps the first response. A missing router stops the request. No other model is substituted. Defaults resets the three controls before Save. A saved change applies on the next read for that account. Existing scrolls are not automatically rescanned.

For a replacement, confirm the exact ID, plan access, image support, streamed Responses with storage off, parameter support and any retirement date. Start with both specialists off. Use a new disposable scroll containing a Spanish sentence, mixed-case product name, date, circled text, starred task, crossed-out task, question and arrow diagram. Refresh explicitly. Check legibility, omissions, invented tasks, arrows, elapsed time and token totals against the current model. Then exercise each specialist separately. For a failed trial, select the prior IDs or Defaults and save. History retains earlier generated documents.

For a shipped default change, update src/ModelPolicy.java and the catalog fixtures, rerun the checks and update the user guide. Leave optional reasoning settings unset unless verified for that ID. Review the OAuth, catalog and response stream separately if access fails. The public watch covers retirement notices only.

## Releases

Update the manifest version and handoff. Run the checks above. On the original signing machine, verify the local key and password files are present together, then run build.py, tests/arm.py and package_source.py with Python. Verify the installed version and APK checksum after an in-place install with install.py. Never install a CI build over user data. Never uninstall a user's notebook to change signing keys.

Record a tested version tag and keep the working tree clean. For a regression, revert the relevant change in Git, increment the Android version code, rerun verification and install a forward fix signed with the same key. Keep an earlier editable export if a change affects the file format. No automated job deploys to a tablet, posts credentials, publishes APKs or invokes an inference model.
