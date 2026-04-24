#!/usr/bin/env python3
"""
Syntax check script - runs check_syntax.py
"""
import subprocess
import sys

result = subprocess.run([sys.executable, "check_syntax.py"], cwd=r"c:\Users\prajw\AndroidStudioProjects\Minorproject")
sys.exit(result.returncode)
