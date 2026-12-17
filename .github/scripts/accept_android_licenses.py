import os
import subprocess


sdkmanager = os.path.join(
    os.environ["ANDROID_HOME"], "cmdline-tools", "latest", "bin", "sdkmanager"
)
subprocess.run([sdkmanager, "--licenses"], input=b"y\n" * 100, check=True)
