# Scoring

The model keeps one climber's rating (**theta**) and accumulated points in memory. Each boulder has a grading system, grade, attempt count, sent flag, and repeat flag. The following steps match the runtime calculation order.

## 1. Normalize and resolve grades

The JustGoUp adapter standardizes known gym names to `Steinbock`, `Boulderbar`, or `Boulder Monkeys`. At Steinbock, numeric grades written with an unsupported trailing `+` (for example `V5+`) become `V5`. True Fontainebleau plus grades such as `6a+` are unchanged. IDs, attempts, timestamps, and all other metadata are preserved.

`ProgressionModel` looks up bouldering difficulties in an immutable `GradeCatalog`.
The catalog can be created from `grade_lookup.csv`, a caller-owned `Reader`,
or preloaded `Grade` values, so the scoring engine has no required filesystem access.
Each grade supplies a difficulty **beta** (`betaMid`) and neighboring grade bounds.
Theta and beta share a numerical scale.

- At **Steinbock**, `gradeType=V` with grade `4` resolves to **`sb-4`**, not `v-V4`. The local SB scale in the lookup has grades 1-8.
- At other gyms, `gradeType=V` resolves to the normal V-scale. An explicitly declared `SB` grade always uses the Steinbock scale.
- `gradeType=FRENCH` grade `6a+` resolves to Fontainebleau `font-6A+` (not roped French grading), including at Boulderbar and Boulder Monkeys.
- Grades not present in the local SB lookup are excluded from scoring and reported separately. In the supplied data these are 18 grade-0 records and one `B`. Their original JSON records remain intact. Other unknown grades are rejected instead of guessed.

All **scored** boulders in the bundled backup use exact lookup grades. If an unknown `Vn+` grade from another gym is supplied, the adapter can estimate beta halfway between `Vn` and `V(n+1)` and marks it as approximate. Additional grades do not change the bounds of standard grades.

Sessions and climbs are replayed in recorded time order. Original timestamp strings are not modified; empty sessions are reported but not scored.

## 2. Update ability for each attempt

For current ability theta and difficulty beta, the predicted send probability is:

```text
effectiveBeta = previous grade beta in the same system if repeated, else beta
p = 1 / (1 + exp(effectiveBeta - theta))
theta_next = theta + k * weight * (outcome - p_current)
```

The default `k` is `0.20`. For a repeat, the model uses the beta of **one lower reference grade in the same grading system**, including Fontainebleau `+` steps. Standard grades always use the fixed reference ladder: adding an interpolated grade cannot change their repeat probabilities. An interpolated grade may use the preceding grade in the extended ladder. At the lowest grade, beta stays unchanged (no deduction). Steinbock uses SB grades only; there is no cross-system conversion. The original beta and its theta bounds remain unchanged; both predictions and theta updates use the effective beta. A repeat still has only 25% of the normal rating influence and receives only 25% of the reward. A first-try success is counted when `sent=true` and `attempts=1`, including repeated climbs. For a successful climb, earlier attempts are failures (`outcome=0`) and the final one is a success (`outcome=1`). Unsuccessful climbs contain only failures. Failure weights diminish as `1, 1/2, 1/4, 1/8, 1/16`; later failures have zero weight. A successful final attempt receives weight `2^(-min(numberOfFailures, 5))`. Repeated climbs use 25% of these weights. The working theta is constrained by grade and dataset bounds and evolves within the session.

## 3. Calibrate for three sessions

The first **three finalized sessions containing at least one scorable boulder** are calibration sessions. They update theta and save **100% of the working theta change**, but awarded Base, Surprise, and Grit points are **zero**, even while the session is open. Empty sessions or sessions containing only unsupported SB grades do not use a calibration slot. The fourth scored session earns points immediately. `calibrationSessions` defaults to `3` and can be set to `0`.

After calibration, each completed session also saves **100%** of its working theta change by default. `sessionContribution` remains configurable (for example `0.25` for damping), but the default is `1.0`. There is no retroactive payment at the end of calibration.

## 4. Calculate rewards after calibration

Rewards use the probability from *before* each boulder (limited to `[1e-12, 1 - 1e-12]` for numerical stability), not the probability after failures. The model calculates:

```text
d = 2 ^ clamp(beta / 4, 0, 5)
I = 4 * p * (1 - p)

sendBase     = d * (2 + 0.25 * I)
sendSurprise = sendBase * min(0.25, -0.12 * ln(p))
failBase     = d * 0.25 * I
failSurprise = d * min(0.10, -0.05 * ln(1 - p))

C = sendBase + sendSurprise
F = failBase + failSurprise
f = failed attempts
grit = p * max(0, C - F) * f / (f + 5)
```

Here `4` in the information formula is a **normalization factor**, not a reward tuning parameter: Rasch Fisher information `p * (1 - p)` reaches a maximum of `0.25` at `p = 0.5`, so multiplying by `4` puts `I` between `0` and `1`. The other numerical coefficients are documented as private constants in `RewardModel.kt` and determine the reward policy.

Base and Surprise use the send or failure formulas depending on the result; Grit can apply to either. Base, Surprise and Grit are multiplied by `0.25` for a repeated boulder. The imported flash flag is descriptive and does not change scoring. During calibration gross formula values may be calculated, but awarded values and session totals remain zero.

## 5. Finish or reconstruct the session

Boulders are processed sequentially. A session's total points equal the sum of its awarded boulder points. When a nonempty session is finalized:

```text
contribution = 1.0 by default (including calibration)
savedTheta = clamp(sessionStartTheta + contribution * (workingTheta - sessionStartTheta),
                   thetaMin, thetaMax)
```

Finalization applies this contribution once, even for mixed grading systems. When a session is still open, `logAttempt(..., endOfSession=false)` returns cumulative points but leaves saved theta unchanged. Do **not** sum successive session snapshots; use the last snapshot for the current total, or `snapshot.climbs.last().points.total` for the last boulder's award.

`logSession(sessionId, attempts)` grades a full session at once; `logAttempt(sessionId, attempt, endOfSession=...)` reconstructs it one boulder at a time. Both paths share the same scoring and calibration logic. Run `sh run.sh examples` to see three calibration sessions followed by a fourth rewarded session in both modes.

One model instance represents one climber. It does not infer repeat history or deduplicate persisted boulder IDs; the application owns that responsibility.

## 6. Save, restore and summarize

After a finalized session, call `saveState()`. The immutable `ProgressionState` contains theta, accumulated awarded points, completed scorable sessions, `scoringVersion`, and a SHA-256 `configFingerprint`. The fingerprint covers the complete loaded grade lookup (including extra grades), initial theta, learning rate, session contribution, calibration count, and mixed-system policy. Save these fields with the climber in the application. Neither an open session nor its trace can be saved through this API.

To restore, create an equally configured model and call `loadState(state)`. An incompatible version, grade lookup, or parameter is rejected via `IncompatibleScoringStateException`; nothing is loaded. If the application provides the **complete previously finalized history**, `JustGoUpReplay.resumeOrRecalculate(completedHistory, gradeCsv, savedState, nextSession = nextSession)` restores directly when compatible, or replays that history and returns a rebuilt model when incompatible. The optional `nextSession` supplies new grade definitions without scoring that session. A missing state also triggers reconstruction. Do not include an unfinished or next-to-be-scored session in `completedHistory`. The model does not store IDs or manage the app's database transactions or duplicate protection. Snapshots from v7 and earlier must be rebuilt (current version: `bouldering-v8`).

Each `ClimbResult.reward()` returns a `BoulderReward` holding awarded Base, Surprise and Grit plus its grade and attempt metadata. Each `SessionResult.rewards()` returns the boulder rewards scored so far; `SessionResult.rewardSummary()` returns totals by category plus boulder, send, flash, repeat, attempt and grade counts. `RewardSummarizer().summarize(listOfRewards)` accepts rewards from any number of sessions and simply aggregates them without recalculating points. The returned grade keys identify the original scales (for example `sb-5`). Summary counts exclude unsupported/skipped grades; the original JSON and skipped-boulder report preserve those records. During the three calibration sessions, awarded reward components are zero.

## 7. Check predictive accuracy

Run `sh run.sh brier` to inspect the current policy's first-attempt Brier score: mean `(predicted first-try chance - actual 0/1 first-try outcome)^2` for scored boulders. Predictions are captured before processing each boulder. The command reports chronological blocks, repeat/nonrepeat results, and gyms. On the included backup, one-grade-easier repeats score **0.10765**, versus **0.10529** from the previous fixed +3 policy in the earlier benchmark. Those retrospective scores from one climber do not establish accuracy for others.
