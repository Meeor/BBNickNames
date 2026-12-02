"""Build and package the three installable BBNickNames multi-version JARs."""

import argparse
import json
import re
import subprocess
from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile, ZipInfo


ROOT = Path(__file__).resolve().parent
DEFAULT_TARGET = "1.21.11"
PAPER_UNAVAILABLE = {"1.21.2", "26.1"}
OUTPUT = ROOT.parent / "dist"
PAPER_SERVER = "kr/meeor/nickname/server/"
PAPER_MAIN = PAPER_SERVER + "NicknamePlugin.class"
PAPER_RUNTIME = PAPER_SERVER + "PaperPluginRuntime.class"
PAPER_TARGET_METADATA = "META-INF/bbnicknames/paper-target.properties"


def release_settings():
    targets = {}
    for line in (ROOT / "gradle/minecraft-fabric-api.properties").read_text().splitlines():
        if line.strip() and not line.startswith("#"):
            target, api = line.split("=", 1)
            if target in targets or not re.fullmatch(r"[0-9]+\.[0-9]+(?:\.[0-9]+)?", target):
                raise ValueError(f"Invalid or duplicate Minecraft version: {target}")
            targets[target] = api
    return targets


def java_release(target):
    if target.startswith("26."):
        return 25
    if target in {"1.20.1", "1.20.2", "1.20.3", "1.20.4"}:
        return 17
    return 21


def write(archive, name, data, compression=ZIP_DEFLATED):
    entry = ZipInfo(name)
    entry.compress_type = compression
    entry.external_attr = 0o644 << 16
    archive.writestr(entry, data)


def write_json(archive, name, data):
    write(archive, name, (json.dumps(data, indent=2) + "\n").encode())


def target_path(platform, target, version):
    default = target == DEFAULT_TARGET
    if platform == "paper":
        directory = ROOT / "server-plugin" / "build"
        name = "BBNick-server-plugin"
        if not default:
            directory /= Path("versions") / target
            name += f"-{target}"
    elif platform == "server":
        directory = ROOT / "server-fabric" / "build"
        name = "BBNick-server-fabric"
        if not default:
            directory /= Path("targets") / target
            version += f"+mc{target}"
    else:
        directory = ROOT / "client-fabric" / "build"
        name = "BBNick-client-fabric"
        if not default:
            directory /= Path("targets") / target
            name += f"-{target}"
    return directory / "libs" / f"{name}-{version}.jar"


def require_class(archive, name, release):
    with archive.open(name) as stream:
        header = stream.read(8)
    if len(header) != 8 or header[:4] != b"\xca\xfe\xba\xbe" or int.from_bytes(header[6:8], "big") != release + 44:
        raise ValueError(f"{archive.filename}: {name} is not a Java {release} class")


def paper_host_entry(name):
    return name.endswith(".class") and (
        name in {
            PAPER_MAIN, PAPER_SERVER + "config/MessageConfig.class", PAPER_SERVER + "config/ConfigLoader.class",
            PAPER_SERVER + "profile/PrefixStatusSlots.class", PAPER_SERVER + "profile/NicknameProfile.class",
        }
        or name.startswith((
            "kr/meeor/nickname/api/", "kr/meeor/nickname/common/", PAPER_SERVER + "bootstrap/",
            PAPER_SERVER + "NicknamePlugin$", PAPER_SERVER + "profile/NicknameProfile$",
        ))
    )


def package_paper(destination, version, targets):
    with ZipFile(destination, "w") as bundle:
        with ZipFile(target_path("paper", "1.20.1", version)) as base:
            descriptor = base.read("plugin.yml")
            if (
                not re.search(rb"(?m)^api-version:\s*['\"]?1\.20['\"]?\s*$", descriptor)
                or not re.search(rb"(?m)^main:\s*kr\.meeor\.nickname\.server\.NicknamePlugin\s*$", descriptor)
            ):
                raise ValueError("The Paper bootstrap descriptor must support Paper 1.20.1")
            require_class(base, PAPER_MAIN, 17)
            require_class(base, PAPER_SERVER + "bootstrap/PaperLifecycle.class", 17)
            write(bundle, "plugin.yml", descriptor)
            for name in sorted(base.namelist()):
                if paper_host_entry(name):
                    require_class(base, name, 17)
                    write(bundle, name, base.read(name))
        write(bundle, "supported-targets.properties",
              "".join(f"{target}={java_release(target)}\n" for target in targets).encode("ascii"))
        for target in targets:
            source = target_path("paper", target, version)
            with ZipFile(source) as implementation:
                target_id = implementation.read(PAPER_TARGET_METADATA).decode("ascii")
                if not {f"minecraftVersion={target}", f"javaVersion={java_release(target)}"}.issubset(target_id.splitlines()):
                    raise ValueError(f"{source} does not declare exact Paper target {target}")
                require_class(implementation, PAPER_RUNTIME, java_release(target))
                for resource in ("config.yml", "messages.yml", "players.yml"):
                    implementation.getinfo(resource)
            write(bundle, f"META-INF/bbnicknames/paper/{target}.jar", source.read_bytes(), ZIP_STORED)


def package_fabric(destination, version, targets, side, loader):
    implementation_id = "bbnicknames_server" if side == "server" else "bbnicknames"
    expected_entry = (
        "kr.meeor.nickname.fabric.server.FabricNickServer" if side == "server"
        else "kr.meeor.nickname.client.BrickBoxNicknameClient"
    )
    nested = []
    with ZipFile(destination, "w") as bundle:
        for target, api in targets.items():
            source = target_path(side, target, version)
            java = java_release(target)
            minimum_loader = loader if target == DEFAULT_TARGET else "0.20.1"
            with ZipFile(source) as implementation:
                metadata = json.loads(implementation.read("fabric.mod.json"))
                expected = {
                    "minecraft": target, "java": f">={java}", "fabricloader": f">={minimum_loader}",
                    "fabric-api": f">={api}",
                }
                if (
                    (metadata["id"], metadata["version"], metadata["environment"])
                    != (implementation_id, version, side)
                    or any(metadata["depends"].get(key) != value for key, value in expected.items())
                    or metadata["entrypoints"].get(side) != [expected_entry]
                ):
                    raise ValueError(f"Unexpected Fabric metadata in {source}")
                require_class(implementation, expected_entry.replace(".", "/") + ".class", java)
                for jar in metadata.get("jars", []):
                    implementation.getinfo(jar["file"])
                for config in metadata["mixins"]:
                    implementation.getinfo(config if isinstance(config, str) else config["config"])
            nested_path = f"META-INF/jars/mc-{target}.jar"
            write(bundle, nested_path, source.read_bytes(), ZIP_STORED)
            nested.append({"file": nested_path})
        write_json(bundle, "fabric.mod.json", {
            "schemaVersion": 1,
            "id": f"{implementation_id}_bundle",
            "version": version,
            "name": f"BBNickNames Fabric {side.title()}",
            "environment": side,
            "depends": {
                "minecraft": list(targets),
                "java": ">=17",
                "fabricloader": f">={loader}",
                implementation_id: f"={version}",
            },
            "jars": nested,
        })


def build_target(args, target, task, platform):
    command = [
        args.gradle, "--console=plain", f"-Ptarget_minecraft={target}",
        f"-Ptarget_platform={platform}", task,
    ]
    if args.offline:
        command.append("--offline")
    subprocess.run(command, cwd=ROOT, check=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--gradle", default="gradle", help="Gradle 9.6+ executable")
    parser.add_argument("--offline", action="store_true", help="resolve builds from the local Gradle cache")
    parser.add_argument("--reuse-fabric", action="store_true", help="use existing version-specific Fabric artifacts")
    parser.add_argument("--reuse-paper", action="store_true", help="use existing version-specific Paper artifacts")
    args = parser.parse_args()
    targets = release_settings()
    paper = tuple(target for target in targets if target not in PAPER_UNAVAILABLE)
    version = re.search(r'^version = "([^"]+)"$', (ROOT / "build.gradle.kts").read_text(), re.M)[1]
    loader = re.search(r"^fabric_loader_version=(.+)$", (ROOT / "gradle.properties").read_text(), re.M)[1]
    if not args.reuse_fabric:
        for target in targets:
            build_target(args, target, ":server-fabric:assemble", "fabric-server")
            build_target(args, target, ":client-fabric:assemble", "fabric-client")
    if not args.reuse_paper:
        for target in paper:
            build_target(args, target, ":server-plugin:assemble", "paper")

    OUTPUT.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=OUTPUT) as temporary:
        stage = Path(temporary)
        package_fabric(stage / f"BBNick-fabric-server-{version}.jar", version, targets, "server", loader)
        package_fabric(stage / f"BBNick-fabric-client-{version}.jar", version, targets, "client", loader)
        package_paper(stage / f"BBNick-paper-{version}.jar", version, paper)
        for jar in sorted(stage.iterdir()):
            with ZipFile(jar) as archive:
                if (corrupt := archive.testzip()) is not None:
                    raise ValueError(f"{jar.name} has a corrupt entry: {corrupt}")
        for jar in sorted(stage.iterdir()):
            destination = OUTPUT / jar.name
            jar.replace(destination)
            print(destination)


if __name__ == "__main__":
    main()
