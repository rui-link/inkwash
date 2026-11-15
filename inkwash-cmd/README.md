# Inkwash CMD

English · [中文](README.zh-CN.md)

<p align="center">
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/Java-25-orange?style=flat-square&logo=openjdk&logoColor=white" alt="Java 25"/></a>
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/Picocli-4.7.7-4051B5?style=flat-square" alt="Picocli 4.7.7"/></a>
  <a href="#"><img src="https://img.shields.io/badge/Offline%20issuing-%E2%9C%93-green?style=flat-square" alt="Offline issuing"/></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-informational?style=flat-square" alt="License GPL-3.0"/></a>
</p>

`inkwash-cmd` is **Inkwash**'s offline licensing tool: a cross-platform Java CLI that generates the RSA key pair,
issues `license.dat` license files, verifies licenses, and prints the local machine code. It shares both the license
data format and the verification logic with [`inkwash-api`](../inkwash-api/README.md).

## Tech Stack

| Component | Version / notes |
|-----------|------------------|
| Java | 25 |
| CLI framework | Picocli 4.7.7 |
| JSON | Jackson (tools.jackson) 3.x |
| Output | Jansi 2.4.3 (ANSI colors) |
| Logging | SLF4J (api + simple) |

## Features

- **Offline workflow**: the issuing machine never touches the network, and delivery works even when the target
  machine has no internet access.
- **Machine-code binding**: each license file is bound to the target machine's fingerprint (soft binding), preventing
  one license from being copied indefinitely.
- **Multiple editions**: `personal` (30 users) / `professional` (100 users) / `enterprise` (unlimited) / `trial` (10 users).
- **Verification as delivery**: `validate` verifies with the delivery public key, using the same rules as the backend API.

## Building

```bash
cd inkwash-cmd
mvn clean package -DskipTests
```

This produces the executable JAR `target/inkwash-cmd-0.5.1.jar` (requires JDK 25 and Maven installed).

## Subcommands

| Subcommand | Purpose | Main parameters (checked verbatim against the source `@Option`s) |
| --- | --- | --- |
| `--help` | Print usage | none |
| `keygen` | Generate an RSA key pair and write PEM files | `-k/--private-key-file <PATH>`, `--public-key-file <PATH>`, `--force` |
| `generate` | Read the private key and issue the license envelope `{content, signature}` | details in [License Issuance](#license-issuance) |
| `validate` | Verify a license file and output `signatureValid`, time dimensions, machine-code match, etc. | `--license <FILE>`, `--public-key-file <PATH>` (or `INKWASH_PUBLIC_KEY`), `-m/--machine <CODE>` |
| `machine-code` (alias `info`) | Print this machine's code (32 consecutive hex chars) | none |

## License Issuance

```bash
# 1. Get the target machine's code (run it on the customer's machine, or have ops report it)
java -jar inkwash-cmd-0.5.1.jar machine-code

# 2. The administrator issues the license on an **offline issuing machine** (example: professional edition, bound to the customer's machine code)
java -jar inkwash-cmd-0.5.1.jar generate \
  --holder "Company." \
  --email user@example.com \
  --edition professional \
  --machine <32-char hex machine code> \
  --private-key-file inkwash-private-key.pem \
  --output license.dat
```

Other key parameters (all reachable from the command line):

| Parameter | Description |
| --- | --- |
| `-t/--type PERMANENT \| TRIAL` | License type |
| `-d/--days <N>` | Validity window written to `expirationDate` for the record only (0 = permanent; TRIAL defaults to 30; **not enforced at runtime**) |
| `-u/--users <N>` | Maximum user count (0 = the edition default) |
| `-s/--subject` | License subject name (defaults to `Inkwash`) |
| `--output <FILE>` | Write to FILE instead of stdout; refuses to overwrite an existing file unless `--force` is given |
| `--force` | Allow `--output` to replace an existing file |
| `--json` | Emit one machine-readable JSON object (holder, dates, modules, `keyId`, license/output) for audit pipelines |
| `--features` | Feature whitelist (comma-separated; currently recorded only at runtime — see the boundaries section below) |
| `--machine-auto` | Bind the **issuing machine's own** code (handy for local demos) |
| `INKWASH_PRIVATE_KEY` / `INKWASH_PUBLIC_KEY` | Pass keys via environment variables instead of the `--*-file` parameters |

### Environment Variables and Precedence

- **There are only two ways to pass a key**: the `--private-key-file` / `--public-key-file` path parameters, or the
  environment variables `INKWASH_PRIVATE_KEY` / `INKWASH_PUBLIC_KEY` (Base64 secrets — not PEM file paths). When both are
  provided, **the `--*-file` path parameters win**.
- The backend deployment side uses different names: `inkwash-api` overrides the built-in public key via the
  `LICENSE_PUBLIC_KEY` environment variable (Spring property `license.public-key`) — unrelated to the CLI.

## License Verification Boundaries

- The **expiration date (`expirationDate`) of `license.dat` is a recorded field**: the current version does not enforce it
  at startup (a design decision, same rule on the CLI and API sides). If you need an expiry policy, the delivery contract
  governs before you deliver.
- What `validate` proves is only that "**the caller's public key verifies it**" — it cannot prove the file was issued by the
  vendor; anchor your trust in the fingerprint of the public key the delivered party uses (the procedure is above).
- The machine code is a fingerprint-hash soft binding, suitable for cost control in formal delivery scenarios (it does not
  stand up to deliberate hardware spoofing). Interface authorization for `system`/`cms`/`monitor` is enforced on the API
  side via public key installation + the License interceptor.

## Enabling License Verification

- Set `LICENSE_PUBLIC_KEY` on the API host so it can verify your signature.
- Place the signed `license.dat` on the API classpath (`inkwash-api/src/main/resources/license.dat`).
  The repository bundles a local development license — replace it with your own signed file and restart the API.

## Security Notes

**The keys are the only thing that gives the licensing system any value — leak them, and anyone can mint identical
licenses for free.**

1. **The private key never leaves the issuing machine**: keep that machine offline/isolated; `keygen` tightens the PEM
   file permissions to owner-read-only after writing (POSIX platforms). The generated result **must be backed up
   offline and never committed to git** — the root `.gitignore` already rejects `*.pem` globally.
2. Environment variables like `INKWASH_PRIVATE_KEY` can leak via shell history and process listings; prefer
   `--private-key-file` in delivery scripts.
3. `keygen` writes to `./inkwash-private-key.pem` by default (relative to the current working directory) — **never run
   keygen inside any git working tree**.
4. When delivering, hand over only `license.dat` and the public key (`INKWASH_PUBLIC_KEY` or the public-key PEM);
   **never** give the private key to the customer. At runtime, deploy the public key to the backend as needed
   (the `LICENSE_PUBLIC_KEY` environment variable — see `inkwash-api/README.zh-CN.md` and its English edition).

## License

This project is released under [GPL-3.0](../LICENSE). For commercial use, contact the author for licensing at
different tiers (see the commercial license notes in the root README).
