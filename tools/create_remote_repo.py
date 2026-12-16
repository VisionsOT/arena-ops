#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
在 GitHub / Gitee 上创建远程仓库并把本地仓库推上去
==================================================

为什么需要 token：
  GitHub/Gitee 的建仓与推送都必须认证。本机没有配置任何凭据助手（MinGit 不含
  Git Credential Manager），也没有 SSH key，所以只能用一个临时访问令牌。

安全建议：
  1. 用「经典 PAT + 最小权限」：GitHub 只需勾 `repo`；有效期设 7 天。
  2. 用完立刻在设置页撤销（Revoke）。
  3. 不要把 token 写进任何文件或提交进仓库。

用法（推荐：从环境变量读，不落到命令行历史里）：
  set GH_TOKEN=ghp_xxx            # Windows
  export GH_TOKEN=ghp_xxx         # Linux/macOS
  python tools/create_remote_repo.py --platform github --name arena-ops

其它参数：
  --private        创建私有仓库（默认公开）
  --desc "..."     仓库描述
  --branch main    要推送的分支（默认 main）
  --skip-push      只建仓，不推送
"""

import argparse
import json
import os
import subprocess
import sys
import urllib.error
import urllib.request

GIT_CANDIDATES = ["git", r"D:\arenaops-rt\git\cmd\git.exe"]

API = {
    "github": "https://api.github.com",
    "gitee": "https://gitee.com/api/v5",
}


def find_git():
    for c in GIT_CANDIDATES:
        try:
            subprocess.run([c, "--version"], capture_output=True, check=True)
            return c
        except Exception:
            continue
    return None


def http(method, url, token, payload=None, platform="github"):
    data = None
    headers = {
        "User-Agent": "arena-ops-deployer",
        "Accept": "application/json",
        "Content-Type": "application/json",
    }
    if platform == "github":
        headers["Authorization"] = "Bearer " + token
        headers["X-GitHub-Api-Version"] = "2022-11-28"
    else:  # gitee：token 走 query 参数
        sep = "&" if "?" in url else "?"
        url = f"{url}{sep}access_token={token}"
    if payload is not None:
        data = json.dumps(payload).encode("utf-8")
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            body = r.read().decode("utf-8", "ignore")
            return r.status, (json.loads(body) if body.strip() else {})
    except urllib.error.HTTPError as e:
        body = e.read().decode("utf-8", "ignore")
        try:
            parsed = json.loads(body)
        except Exception:
            parsed = {"raw": body}
        return e.code, parsed
    except Exception as e:
        return -1, {"error": str(e)}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--platform", choices=["github", "gitee"], default="github")
    ap.add_argument("--name", required=True, help="仓库名，如 arena-ops")
    ap.add_argument("--private", action="store_true")
    ap.add_argument("--desc", default="ArenaOps 游戏运营与对局治理平台（软件开发实践课程项目）")
    ap.add_argument("--branch", default="main")
    ap.add_argument("--skip-push", action="store_true")
    args = ap.parse_args()

    token = os.environ.get("GH_TOKEN") or os.environ.get("GITEE_TOKEN")
    if not token:
        print("[错误] 未找到 token。请先设置环境变量：")
        print("  Windows : set GH_TOKEN=你的token")
        print("  Linux   : export GH_TOKEN=你的token")
        return 2

    git = find_git()
    if not git:
        print("[错误] 未找到 git")
        return 2

    project = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    os.chdir(project)

    print(f"[1/4] 校验 token（{args.platform}）...")
    if args.platform == "github":
        code, me = http("GET", API["github"] + "/user", token, platform="github")
        login = me.get("login")
    else:
        code, me = http("GET", API["gitee"] + "/user", token, platform="gitee")
        login = me.get("login")
    if code != 200 or not login:
        print(f"  [失败] code={code} 返回={str(me)[:300]}")
        print("  常见原因：token 无效/过期、缺少 repo 权限、或网络无法访问 API")
        return 1
    print(f"  [OK] 已认证为 {login}")

    print(f"[2/4] 创建仓库 {args.name}（{'私有' if args.private else '公开'}）...")
    payload = {
        "name": args.name,
        "description": args.desc,
        "private": bool(args.private),
        "auto_init": False,          # 关键：不要初始化，避免 non-fast-forward
        "has_issues": True,
        "has_wiki": False,
    }
    if args.platform == "github":
        code, res = http("POST", API["github"] + "/user/repos", token, payload, "github")
        html = res.get("html_url")
        clone = res.get("clone_url")
    else:
        payload["path"] = args.name
        code, res = http("POST", API["gitee"] + "/user/repos", token, payload, "gitee")
        html = res.get("html_url")
        clone = res.get("html_url", "").replace("gitee.com", "gitee.com") + ".git" if res.get("html_url") else None

    if code in (201, 200):
        print(f"  [OK] 仓库已创建：{html}")
    elif code == 422 or "already exists" in str(res).lower() or "已被" in str(res):
        print("  [跳过] 仓库已存在，直接使用")
        if args.platform == "github":
            clone = f"https://github.com/{login}/{args.name}.git"
            html = f"https://github.com/{login}/{args.name}"
        else:
            clone = f"https://gitee.com/{login}/{args.name}.git"
            html = f"https://gitee.com/{login}/{args.name}"
    else:
        print(f"  [失败] code={code} 返回={str(res)[:300]}")
        return 1

    if args.skip_push:
        print("[3/4] 已跳过推送")
        return 0

    print(f"[3/4] 配置 remote 并推送 {args.branch} ...")
    remotes = subprocess.run([git, "remote"], capture_output=True, text=True).stdout.split()
    if "origin" in remotes:
        subprocess.run([git, "remote", "set-url", "origin", clone], check=True)
    else:
        subprocess.run([git, "remote", "add", "origin", clone], check=True)

    # 用一次性 Authorization 头推送：token 不进 .git/config、也不写进 URL 之外的任何地方
    import base64
    basic = base64.b64encode(f"{login}:{token}".encode()).decode()
    r = subprocess.run(
        [git, "-c", f"http.extraHeader=Authorization: Basic {basic}",
         "push", "--quiet", "-u", "origin", f"HEAD:{args.branch}"],
        capture_output=True, text=True)
    if r.returncode != 0:
        print("  [失败] 推送失败：")
        print((r.stderr or r.stdout).replace(token, "***")[:600])
        print("  提示：若分支名不一致，可改用 --branch master；若仓库非空，先 git pull --rebase")
        return 1
    subprocess.run([git, "branch", "--set-upstream-to=origin/" + args.branch],
                   capture_output=True, text=True)

    print("[4/4] 完成")
    print(f"  仓库地址：{html}")
    print(f"  clone   ：{clone}")
    print(f"  提交数  ：{subprocess.run([git, 'rev-list', '--count', 'HEAD'], capture_output=True, text=True).stdout.strip()}")
    print("\n安全提醒：请在设置页撤销这个临时 token（GitHub: Settings → Developer settings → Tokens）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
