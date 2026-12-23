#!/usr/bin/env bash
# =============================================================================
# panova-boot/release.sh — Panova 主后端独立版本管理与打包脚本
#
# 直接运行即可进入交互式菜单（支持 ↑/↓ 方向键选择，无需记任何参数）：
#   ./release.sh
#
# 也支持命令行直跑（便于脚本/CI 调用）：
#   ./release.sh status
#   ./release.sh bump [--bump minor | --version 1.0.0] [--dry-run] [-y]
#   ./release.sh build [--out-dir <DIR>] [--extensions <DIR> | --no-extensions] [--image <平台> [--image-tag <TAG>]] [--no-daemon] [--dry-run] [-y]
#   ./release.sh release [--bump minor | --version 1.0.0] [--out-dir <DIR>] [--extensions <DIR> | --no-extensions] [--image <平台> [--image-tag <TAG>]] [-y]
# =============================================================================
set -euo pipefail

REPO_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DEFAULT_OUT_DIR="${REPO_DIR}/build/release"

if [[ -t 1 ]]; then
  C_RESET=$'\033[0m'; C_BOLD=$'\033[1m'; C_DIM=$'\033[2m'
  C_RED=$'\033[31m'; C_GREEN=$'\033[32m'; C_YELLOW=$'\033[33m'
  C_BLUE=$'\033[34m'; C_CYAN=$'\033[36m'
else
  C_RESET=""; C_BOLD=""; C_DIM=""; C_RED=""; C_GREEN=""; C_YELLOW=""; C_BLUE=""; C_CYAN=""
fi

log()  { printf '%s[INFO]%s  %s\n' "${C_BLUE}" "${C_RESET}" "$*"; }
ok()   { printf '%s[OK]%s    %s\n' "${C_GREEN}" "${C_RESET}" "$*"; }
warn() { printf '%s[WARN]%s  %s\n' "${C_YELLOW}" "${C_RESET}" "$*" >&2; }
err()  { printf '%s[ERROR]%s %s\n' "${C_RED}" "${C_RESET}" "$*" >&2; exit 1; }
hr()   { printf '%s────────────────────────────────────────────────────────────%s\n' "${C_DIM}" "${C_RESET}"; }

usage() {
  cat <<'EOF'
Panova Boot（后端服务）发布管理

用法:
  ./release.sh                  打开发布菜单
  ./release.sh status           查看当前版本号
  ./release.sh bump [选项]      仅修改 build.gradle.kts 中的版本号
  ./release.sh build [选项]     构建当前版本，输出 panova-boot-bootstrap-<version>.jar
  ./release.sh release [选项]   更新版本号并构建

选项:
  -v, --version <VER>     直接指定目标版本号（如 1.0.0、1.1.0、1.0.0-alpha.2）
  -b, --bump <TYPE>       自动递增版本（major/minor/patch/prerelease/release/alpha/beta/rc/premajor/preminor/prepatch）
  -d, --out-dir <DIR>     指定产物输出目录（默认: panova-boot/build/release）
      --extensions <DIR>  挂载指定扩展目录（覆盖 gradle.properties 中的 panovaExtensions）
      --no-extensions     不挂载外部扩展（覆盖 gradle.properties 中的 panovaExtensions）
      --image <平台>      构建可执行 JAR 并导出 Docker 镜像归档，支持 linux/amd64 和 linux/arm64
      --image-tag <TAG>   覆盖导出 Docker 镜像的本地标签（需配合 --image 使用）
      --no-daemon         Gradle 构建附加 --no-daemon
      --dry-run           仅预览将修改的文件或执行的步骤，不实际落盘
  -y, --yes               跳过交互确认
  -h, --help              显示帮助信息
EOF
}

require_python3() {
  command -v python3 >/dev/null 2>&1 || err "未找到 python3，请先安装 Python 3"
}

select_menu() {
  local title="$1"
  shift
  python3 -c '
import os
import select
import sys

title = sys.argv[1]
raw_items = sys.argv[2:]
items = []
for raw in raw_items:
    if "|" in raw:
        val, label = raw.split("|", 1)
    else:
        val, label = raw, raw
    items.append((val, label))

use_tty = sys.stdin.isatty() and sys.stderr.isatty()

can_go_back = any(value == "back" for value, _ in items)
hint = "，Esc 返回" if can_go_back else ""

if not use_tty:
    sys.stderr.write(f"\n{title}\n")
    for idx, (_, label) in enumerate(items, 1):
        sys.stderr.write(f"  {idx}) {label}\n")
    while True:
        sys.stderr.write(f"请选择 [1-{len(items)}] (默认 1): ")
        sys.stderr.flush()
        buf = bytearray()
        while True:
            b = os.read(0, 1)
            if not b or b == b"\n":
                break
            buf.extend(b)
        if not buf and not b:
            sys.exit(130)
        choice = buf.decode("utf-8", errors="ignore").strip() or "1"
        if choice.lower() == "q":
            sys.exit(130)
        if items[0][0] == "run" and choice.lower() in ("y", "yes", "n", "no"):
            print("run" if choice.lower().startswith("y") else "quit")
            sys.exit(0)
        if can_go_back and choice.lower() == "b":
            print("back")
            sys.exit(0)
        if choice.isdigit() and 1 <= int(choice) <= len(items):
            print(items[int(choice) - 1][0])
            sys.exit(0)
        sys.stderr.write(f"无效选项: {choice}，请重新输入\n")

import termios
import tty

RESET = "\033[0m"
BOLD = "\033[1m"
DIM = "\033[2m"
CYAN = "\033[36m"

idx = 0
total = len(items)
rendered = 0


def render():
    global rendered
    if rendered:
        sys.stderr.write(f"\033[{rendered}A")
    lines = [
        f"{BOLD}{title}{RESET} {DIM}(↑/↓ 选择，回车确认{hint}，q 退出){RESET}"
    ]
    for i, (_, label) in enumerate(items):
        num = f"{i + 1})"
        if i == idx:
            lines.append(f"  {CYAN}{BOLD}❯ {num} {label}{RESET}")
        else:
            lines.append(f"    {DIM}{num}{RESET} {label}")
    for line in lines:
        sys.stderr.write(f"\033[2K\r{line}\n")
    sys.stderr.flush()
    rendered = len(lines)


fd = sys.stdin.fileno()
old_settings = termios.tcgetattr(fd)
sys.stderr.write("\033[?25l")
try:
    tty.setcbreak(fd)
    render()
    while True:
        ch = os.read(fd, 1).decode("ascii", errors="ignore")
        if ch in ("\r", "\n"):
            chosen = items[idx][0]
            break
        if ch in ("\x03", "\x04", "q", "Q"):
            sys.exit(130)
        if ch == "\x1b":
            if not select.select([fd], [], [], 0.12)[0]:
                if can_go_back:
                    chosen = "back"
                    break
                sys.exit(130)
            nxt = os.read(fd, 1).decode("ascii", errors="ignore")
            if nxt in ("[", "O"):
                code = os.read(fd, 1).decode("ascii", errors="ignore")
                if code == "A":
                    idx = (idx - 1) % total
                    render()
                elif code == "B":
                    idx = (idx + 1) % total
                    render()
            else:
                sys.exit(130)
        elif ch in ("k", "K"):
            idx = (idx - 1) % total
            render()
        elif ch in ("j", "J"):
            idx = (idx + 1) % total
            render()
        elif ch.isdigit():
            n = int(ch)
            if 1 <= n <= total:
                idx = n - 1
                render()
                chosen = items[idx][0]
                break
except KeyboardInterrupt:
    sys.exit(130)
finally:
    termios.tcsetattr(fd, termios.TCSADRAIN, old_settings)
    sys.stderr.write("\033[?25h")
    sys.stderr.flush()

print(chosen)
' "$title" "$@"
}

run_py() {
  python3 - "$REPO_DIR" "$@" <<'PYEOF'
import re
import sys
from pathlib import Path

repo = Path(sys.argv[1])
action = sys.argv[2]
gradle_file = repo / "build.gradle.kts"

SEMVER_RE = re.compile(
    r"^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)"
    r"(?:-([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?"
    r"(?:\+([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?$"
)
GRADLE_VER_RE = re.compile(r'^(version\s*=\s*")([^"]+)(")', re.MULTILINE)


def parse_semver(ver: str):
    m = SEMVER_RE.match(ver.strip())
    if not m:
        return None
    return {
        "major": int(m.group(1)),
        "minor": int(m.group(2)),
        "patch": int(m.group(3)),
        "pre": m.group(4),
    }


def compute_bump(current: str, bump_type: str) -> str:
    s = parse_semver(current)
    if not s:
        raise ValueError(f"当前版本号不符合 SemVer 规范: {current}")
    major, minor, patch, pre = s["major"], s["minor"], s["patch"], s["pre"]

    def next_pre_stage(stage: str) -> str:
        order = {"alpha": 1, "beta": 2, "rc": 3}
        if pre:
            parts = pre.split(".")
            cur = parts[0].lower()
            if cur == stage:
                if len(parts) >= 2 and parts[-1].isdigit():
                    parts[-1] = str(int(parts[-1]) + 1)
                    return f"{major}.{minor}.{patch}-" + ".".join(parts)
                return f"{major}.{minor}.{patch}-{pre}.1"
            if cur in order and stage in order and order[stage] > order[cur]:
                return f"{major}.{minor}.{patch}-{stage}.1"
        return f"{major}.{minor}.{patch + 1}-{stage}.1"

    if bump_type == "major":
        return f"{major + 1}.0.0"
    if bump_type == "minor":
        return f"{major}.{minor + 1}.0"
    if bump_type == "patch":
        return f"{major}.{minor}.{patch + 1}"
    if bump_type == "release":
        if not pre:
            raise ValueError(f"当前版本 {current} 已是正式版，无需转正")
        return f"{major}.{minor}.{patch}"
    if bump_type == "prerelease":
        if pre:
            parts = pre.split(".")
            if parts[-1].isdigit():
                parts[-1] = str(int(parts[-1]) + 1)
                return f"{major}.{minor}.{patch}-" + ".".join(parts)
            return f"{major}.{minor}.{patch}-{pre}.1"
        return f"{major}.{minor}.{patch + 1}-alpha.1"
    if bump_type in ("alpha", "beta", "rc"):
        return next_pre_stage(bump_type)
    if bump_type == "premajor":
        return f"{major + 1}.0.0-alpha.1"
    if bump_type == "preminor":
        return f"{major}.{minor + 1}.0-alpha.1"
    if bump_type == "prepatch":
        return f"{major}.{minor}.{patch + 1}-alpha.1"
    raise ValueError(f"不支持的递增类型: {bump_type}")


def read_ver():
    if not gradle_file.exists():
        return None
    m = GRADLE_VER_RE.search(gradle_file.read_text(encoding="utf-8"))
    return m.group(2) if m else None


if action == "current":
    ver = read_ver()
    if not ver:
        sys.stderr.write("未在 panova-boot/build.gradle.kts 中找到 version 声明\n")
        sys.exit(1)
    print(ver)

elif action == "status":
    ver = read_ver()
    print(f"  panova-boot         {ver or '(未找到)'}  （build.gradle.kts）")

elif action == "validate":
    ver = sys.argv[3]
    if not parse_semver(ver):
        sys.stderr.write(f"版本号不合法（需符合 SemVer，如 1.0.0 或 1.0.0-alpha.2）: {ver}\n")
        sys.exit(1)
    print(ver.strip())

elif action == "calc":
    try:
        print(compute_bump(sys.argv[3], sys.argv[4]))
    except ValueError as e:
        sys.stderr.write(f"{e}\n")
        sys.exit(1)

elif action == "candidates":
    cur = sys.argv[3]
    s = parse_semver(cur)
    if not s:
        sys.stderr.write(f"当前版本号不符合 SemVer 规范: {cur}\n")
        sys.exit(1)
    opts = []
    if s["pre"]:
        stage = s["pre"].split(".")[0].lower()
        opts.append((compute_bump(cur, "prerelease"), "递增预发布序号"))
        if stage == "alpha":
            opts.append((compute_bump(cur, "beta"), "切换至 Beta 测试版"))
            opts.append((compute_bump(cur, "rc"), "切换至发布候选版（RC）"))
        elif stage == "beta":
            opts.append((compute_bump(cur, "rc"), "切换至发布候选版（RC）"))
        opts.append((compute_bump(cur, "release"), "将当前预发布版转为正式版"))
        opts.append((compute_bump(cur, "patch"), "递增修订号（patch）"))
        opts.append((compute_bump(cur, "minor"), "递增次版本号（minor）"))
        opts.append((compute_bump(cur, "major"), "递增主版本号（major）"))
    else:
        opts.append((compute_bump(cur, "patch"), "递增修订号（patch）"))
        opts.append((compute_bump(cur, "minor"), "递增次版本号（minor）"))
        opts.append((compute_bump(cur, "major"), "递增主版本号（major）"))
        opts.append((compute_bump(cur, "prepatch"), "下一修订版本的 Alpha 版"))
        opts.append((compute_bump(cur, "preminor"), "下一次版本的 Alpha 版"))
        opts.append((compute_bump(cur, "premajor"), "下一主版本的 Alpha 版"))
    for v, desc in opts:
        print(f"{v}|{v:<16}  {desc}")

elif action == "apply":
    new_ver = sys.argv[3]
    dry_run = sys.argv[4] == "1"
    if not parse_semver(new_ver):
        sys.stderr.write(f"版本号不合法: {new_ver}\n")
        sys.exit(1)
    old_text = gradle_file.read_text(encoding="utf-8")
    m = GRADLE_VER_RE.search(old_text)
    if not m:
        sys.stderr.write("未在 build.gradle.kts 中找到 version = \"...\" 声明\n")
        sys.exit(1)
    old_ver = m.group(2)
    if old_ver == new_ver:
        print("NO_CHANGES")
    else:
        if not dry_run:
            new_text = GRADLE_VER_RE.sub(lambda mm: f'{mm.group(1)}{new_ver}{mm.group(3)}', old_text, count=1)
            gradle_file.write_text(new_text, encoding="utf-8")
        print(f"panova-boot/build.gradle.kts ({old_ver} -> {new_ver})")

else:
    sys.stderr.write(f"未知命令: {action}\n")
    sys.exit(1)
PYEOF
}

ACTION=""
TARGET_VERSION=""
BUMP_TYPE=""
OUT_DIR=""
EXTENSIONS_DIR=""
HAS_EXTENSIONS_FLAG=0
NO_EXTENSIONS=0
IMAGE_PLATFORM=""
IMAGE_TAG=""
GRADLE_NO_DAEMON=0
DRY_RUN=0
ASSUME_YES=0

validate_image_tag() {
  local tag="$1"
  [[ -n "$tag" ]] || err "--image-tag 不能为空"
  [[ "$tag" != -* ]] || err "--image-tag 不能以 - 开头: ${tag}"
  [[ ! "$tag" =~ [[:space:]] ]] || err "--image-tag 不能包含空白字符: ${tag}"
}

parse_args() {
  if [[ $# -gt 0 ]]; then
    case "$1" in
      release|bump|version|build|package|status|help)
        ACTION="$1"
        shift
        ;;
      -h|--help)
        usage; exit 0 ;;
    esac
  fi

  while [[ $# -gt 0 ]]; do
    case "$1" in
      -v|--version)
        [[ $# -ge 2 ]] || err "$1 需要指定版本号"
        TARGET_VERSION="$2"; shift 2 ;;
      -b|--bump)
        [[ $# -ge 2 ]] || err "$1 需要指定递增类型"
        BUMP_TYPE="$2"; shift 2 ;;
      -d|--out-dir)
        [[ $# -ge 2 ]] || err "$1 需要指定输出目录"
        OUT_DIR="$2"; shift 2 ;;
      --extensions)
        [[ $# -ge 2 ]] || err "--extensions 需要指定扩展目录"
        EXTENSIONS_DIR="$2"
        HAS_EXTENSIONS_FLAG=1
        shift 2 ;;
      --no-extensions)
        NO_EXTENSIONS=1
        shift ;;
      --image)
        case "${2:-}" in
          linux/amd64|linux/arm64) IMAGE_PLATFORM="$2"; shift 2 ;;
          *) err "--image 需要指定 linux/amd64 或 linux/arm64" ;;
        esac ;;
      --image-tag)
        [[ $# -ge 2 ]] || err "--image-tag 需要指定镜像标签"
        validate_image_tag "$2"
        IMAGE_TAG="$2"
        shift 2 ;;
      --no-daemon)
        GRADLE_NO_DAEMON=1; shift ;;
      --dry-run)
        DRY_RUN=1; shift ;;
      -y|--yes)
        ASSUME_YES=1; shift ;;
      -h|--help)
        usage; exit 0 ;;
      *)
        err "未知参数: $1（运行 ./release.sh --help 查看用法）" ;;
    esac
  done

  [[ "$ACTION" == "version" ]] && ACTION="bump"
  [[ "$ACTION" == "package" ]] && ACTION="build"
  if [[ "$ACTION" == "help" ]]; then
    usage
    exit 0
  fi

  if [[ "$HAS_EXTENSIONS_FLAG" == "1" && "$NO_EXTENSIONS" == "1" ]]; then
    err "--extensions 与 --no-extensions 不能同时指定"
  fi
  if [[ "$ACTION" == "bump" || "$ACTION" == "status" ]]; then
    if [[ "$HAS_EXTENSIONS_FLAG" == "1" || "$NO_EXTENSIONS" == "1" ]]; then
      err "--extensions 与 --no-extensions 仅适用于构建"
    fi
    [[ -z "$IMAGE_PLATFORM" ]] || err "--image 仅适用于构建"
    [[ -z "$IMAGE_TAG" ]] || err "--image-tag 仅适用于构建"
  fi
  if [[ -n "$IMAGE_TAG" && -z "$IMAGE_PLATFORM" ]]; then
    err "--image-tag 需要配合 --image 使用"
  fi
  if [[ "$ACTION" == "build" && -n "$BUMP_TYPE" ]]; then
    err "build 仅构建当前版本，不支持 --bump"
  fi
  if [[ "$HAS_EXTENSIONS_FLAG" == "1" ]]; then
    [[ -n "$EXTENSIONS_DIR" && -n "${EXTENSIONS_DIR//[[:space:]]/}" ]] || err "--extensions 扩展目录不能为空"
    [[ -d "$EXTENSIONS_DIR" ]] || err "扩展目录不存在: ${EXTENSIONS_DIR}"
    EXTENSIONS_DIR="$(python3 -c 'import os, sys; print(os.path.realpath(sys.argv[1]))' "$EXTENSIONS_DIR")"
  fi
}

confirm() {
  local prompt="$1"
  [[ "$ASSUME_YES" == "1" ]] && return 0
  local ans=""
  printf '%s [Y/n]: ' "$prompt"
  read -r ans || return 1
  [[ -z "$ans" || "$ans" =~ ^[yY]([eE][sS])?$ ]]
}

choose_version_interactive() {
  local cur="$1"
  local items=()
  while IFS= read -r line; do
    [[ -n "$line" ]] && items+=("$line")
  done < <(run_py candidates "$cur")
  items+=("__CUSTOM__|指定版本号" "back|返回上一步")

  local picked custom
  while true; do
    picked="$(select_menu "选择目标版本（当前 ${cur}）" "${items[@]}")" || exit 0
    case "$picked" in
      back) return 1 ;;
      __CUSTOM__)
        while true; do
          printf '输入目标版本号，如 1.0.0-beta.1（留空返回，q 退出）: '
          IFS= read -r custom || exit 0
          [[ -z "$custom" ]] && break
          [[ "$custom" == "q" ]] && exit 0
          if TARGET_VERSION="$(run_py validate "$custom")"; then return 0; fi
        done ;;
      *) TARGET_VERSION="$picked"; return 0 ;;
    esac
  done
}

do_bump() {
  local cur="$1"
  local new_ver="$2"
  hr
  if [[ "$DRY_RUN" == "1" ]]; then
    log "[DRY-RUN] 预览 panova-boot 版本更新: ${cur} -> ${new_ver}"
  else
    log "[panova-boot] 更新版本号: ${cur} -> ${new_ver}"
  fi

  local out=""
  out="$(run_py apply "$new_ver" "$DRY_RUN")"
  if [[ "$out" == "NO_CHANGES" ]]; then
    warn "[panova-boot] 版本号已是 ${new_ver}，无需修改"
  else
    printf '  - %s\n' "$out"
    if [[ "$DRY_RUN" == "1" ]]; then
      ok "[DRY-RUN] panova-boot 版本预览完成，未修改文件"
    else
      ok "[panova-boot] 版本号已更新为 ${new_ver}"
    fi
  fi
}

export_image() (
  local jar="$1" archive="$2" tag="$3"
  local staging
  staging="$(mktemp -d "$(dirname "$archive")/.image.XXXXXX")"
  trap 'rm -rf "$staging"' EXIT
  mkdir -p "$staging/context/panova-boot-bootstrap/build/libs"
  cp "$REPO_DIR/Dockerfile" "$staging/context/"
  cp "$jar" "$staging/context/panova-boot-bootstrap/build/libs/"
  docker buildx build --load --platform "$IMAGE_PLATFORM" --tag "$tag" "$staging/context"
  docker image save --output "$staging/image.tar" "$tag"
  mv -f "$staging/image.tar" "$archive"
  ok "Docker 镜像归档 ${archive}"
)

do_build() {
  local version="$1"
  local out_dir="${OUT_DIR:-${DEFAULT_OUT_DIR}}"
  local expected_jar="${REPO_DIR}/panova-boot-bootstrap/build/libs/panova-boot-bootstrap-${version}.jar"
  local dest_jar="${out_dir}/panova-boot-bootstrap-${version}.jar"
  local archive="${out_dir}/panova-boot-${version}-${IMAGE_PLATFORM#linux/}.tar"
  local tag="${IMAGE_TAG:-panova-boot:${version/+/_}}"
  local gradle_flags=()
  [[ "$GRADLE_NO_DAEMON" == "1" ]] && gradle_flags+=("--no-daemon")
  if [[ "$NO_EXTENSIONS" == "1" ]]; then
    gradle_flags+=("-PpanovaExtensions=")
  elif [[ "$HAS_EXTENSIONS_FLAG" == "1" ]]; then
    gradle_flags+=("-PpanovaExtensions=${EXTENSIONS_DIR}")
  fi

  hr
  log "[panova-boot] 开始构建主后端（版本 ${version}）..."
  if [[ "$DRY_RUN" == "1" ]]; then
    local cmd_str="./gradlew :panova-boot-bootstrap:clean :panova-boot-bootstrap:bootJar"
    if [[ "${#gradle_flags[@]}" -gt 0 ]]; then
      local flag
      for flag in "${gradle_flags[@]}"; do
        if [[ "$flag" == *[[:space:]]* ]]; then
          cmd_str="${cmd_str} \"${flag}\""
        else
          cmd_str="${cmd_str} ${flag}"
        fi
      done
    fi
    log "[DRY-RUN] (cd panova-boot && ${cmd_str})"
    log "[DRY-RUN] 复制 ${expected_jar} -> ${dest_jar}"
    if [[ -n "$IMAGE_PLATFORM" ]]; then log "[DRY-RUN] 导出 ${tag}（${IMAGE_PLATFORM}）到 ${archive}"; fi
    return 0
  fi

  [[ -x "${REPO_DIR}/gradlew" ]] || err "未找到可执行脚本 panova-boot/gradlew"

  (
    cd "$REPO_DIR"
    if [[ "${#gradle_flags[@]}" -gt 0 ]]; then
      ./gradlew :panova-boot-bootstrap:clean :panova-boot-bootstrap:bootJar "${gradle_flags[@]}"
    else
      ./gradlew :panova-boot-bootstrap:clean :panova-boot-bootstrap:bootJar
    fi
  )

  [[ -f "$expected_jar" ]] || err "未找到预期产物 ${expected_jar}（请检查 build.gradle.kts 版本号）"
  mkdir -p "$out_dir"
  cp -p "$expected_jar" "$dest_jar"
  ok "[panova-boot] 已输出: ${dest_jar}"
  ls -lh "$dest_jar"
  if [[ -n "$IMAGE_PLATFORM" ]]; then export_image "$dest_jar" "$archive" "$tag"; fi
}

choose_action_interactive() {
  hr
  printf '%sPanova Boot（后端服务）发布管理%s\n' "${C_BOLD}${C_CYAN}" "${C_RESET}"
  run_py status
  ACTION="$(select_menu "选择发布操作" \
    "build|构建当前版本" \
    "release|更新版本号并构建" \
    "bump|仅更新版本号" \
    "quit|退出脚本")" || exit 0
}

choose_backend_format() {
  local format
  format="$(select_menu "选择后端构建产物" \
    "jar|可执行 JAR" \
    "linux/amd64|可执行 JAR + Docker 镜像归档（linux/amd64）" \
    "linux/arm64|可执行 JAR + Docker 镜像归档（linux/arm64）" \
    "back|返回上一步")" || exit 0
  case "$format" in
    back) return 1 ;;
    jar) IMAGE_PLATFORM="" ;;
    *) IMAGE_PLATFORM="$format" ;;
  esac
}

main() {
  require_python3
  parse_args "$@"
  local requested_image="$IMAGE_PLATFORM"

  if [[ "$ACTION" == "status" ]]; then
    run_py status
    return
  fi

  local current_ver requested_version="$TARGET_VERSION"
  current_ver="$(run_py current)"

  local before_version entered_menu=0
  local step=format previous="" confirm_label choice
  [[ -z "$ACTION" ]] && step=action
  while true; do
    case "$step" in
      action)
        entered_menu=1
        choose_action_interactive
        [[ "$ACTION" == "quit" ]] && return 0
        step=format ;;
      format)
        previous=""
        [[ "$entered_menu" == 1 ]] && previous=action
        IMAGE_PLATFORM="$requested_image"
        if [[ "$ACTION" == "bump" ]]; then
          if [[ "$HAS_EXTENSIONS_FLAG" == "1" || "$NO_EXTENSIONS" == "1" ]]; then
            err "--extensions 与 --no-extensions 仅适用于构建"
          fi
          [[ -z "$IMAGE_PLATFORM" ]] || err "--image 仅适用于构建"
          [[ -z "$IMAGE_TAG" ]] || err "--image-tag 仅适用于构建"
        fi
        if [[ "$ACTION" != bump && -z "$requested_image" && ( "$entered_menu" == 1 || -t 0 ) && "$ASSUME_YES" == 0 ]]; then
          if ! choose_backend_format; then step="${previous:-action}"; continue; fi
          previous=format
        fi
        before_version="$previous"
        step=version ;;
      version)
        previous="$before_version"
        TARGET_VERSION="$requested_version"
        if [[ "$ACTION" == "build" && -n "$BUMP_TYPE" ]]; then
          err "build 仅构建当前版本，不支持 --bump"
        elif [[ "$ACTION" != "build" && -n "$BUMP_TYPE" ]]; then
          [[ -z "$TARGET_VERSION" ]] || err "--bump 与 --version 不能同时指定"
          TARGET_VERSION="$(run_py calc "$current_ver" "$BUMP_TYPE")"
        elif [[ -n "$TARGET_VERSION" ]]; then
          TARGET_VERSION="$(run_py validate "$TARGET_VERSION")"
          if [[ "$ACTION" == "build" && "$DRY_RUN" == "0" && "$TARGET_VERSION" != "$current_ver" ]]; then
            err "当前版本为 ${current_ver}，请用 release 修改版本并打包"
          fi
        elif [[ "$ACTION" == "build" ]]; then
          TARGET_VERSION="$current_ver"
        else
          if ! choose_version_interactive "$current_ver"; then step="${previous:-action}"; continue; fi
          previous=version
        fi
        step=confirm ;;
      confirm)
        hr
        if [[ "$ACTION" == "build" ]]; then
          log "构建版本 ${TARGET_VERSION}"
        else
          log "版本号   ${current_ver} → ${TARGET_VERSION}"
        fi
        if [[ "$ACTION" != "bump" ]]; then
          log "构建产物 可执行 JAR${IMAGE_PLATFORM:+ + Docker 镜像归档（${IMAGE_PLATFORM}）}"
          if [[ -n "$IMAGE_PLATFORM" ]]; then
            log "镜像标签 ${IMAGE_TAG:-panova-boot:${TARGET_VERSION/+/_}}"
          fi
          if [[ "$NO_EXTENSIONS" == "1" ]]; then
            log "扩展挂载 不挂载外部扩展"
          elif [[ "$HAS_EXTENSIONS_FLAG" == "1" ]]; then
            log "扩展挂载 ${EXTENSIONS_DIR}"
          fi
          log "输出目录 ${OUT_DIR:-${DEFAULT_OUT_DIR}}"
        fi
        case "$ACTION" in
          build) confirm_label="构建 ${TARGET_VERSION}" ;;
          bump) confirm_label="写入版本号 ${TARGET_VERSION}" ;;
          release) confirm_label="写入版本号 ${TARGET_VERSION} 并构建" ;;
        esac
        if [[ "$DRY_RUN" == "0" && "$ASSUME_YES" == "0" ]]; then
          if [[ -n "$previous" ]]; then
            choice="$(select_menu "确认执行" "run|${confirm_label}" "back|返回上一步" "quit|退出脚本")" || return 0
            case "$choice" in
              back) step="$previous"; continue ;;
              quit) return 0 ;;
            esac
          else
            confirm "确认${confirm_label}？" || { log "已取消"; return 0; }
          fi
        fi
        break ;;
    esac
  done

  if [[ -n "$IMAGE_PLATFORM" && "$DRY_RUN" == 0 ]]; then
    docker buildx version >/dev/null && docker info >/dev/null || err "构建 Docker 镜像需要运行中的 Docker 引擎和可用的 Buildx"
  fi
  if [[ "$ACTION" != "build" ]]; then
    do_bump "$current_ver" "$TARGET_VERSION"
  fi
  if [[ "$ACTION" != "bump" ]]; then
    do_build "$TARGET_VERSION"
  fi
}

main "$@"
