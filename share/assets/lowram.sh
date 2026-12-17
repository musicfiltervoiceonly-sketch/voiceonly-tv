#!/system/bin/sh
# Optional Low-RAM Guard for Voice Only (strictly opt-in, disabled by default).
# Gently trims only idle cached background apps (`am kill-all` + `am send-trim-memory`)
# when free RAM drops low, preventing Android's OOM killer from terminating the audio filter
# on 1.5-2 GB TVs. Never monitors apps, never changes system settings, never force-stops apps.

TAG=VoiceOnlyLowRam
D=/data/local/tmp
PIDF=$D/.voiceonly-lowram.pid
MEM_NEXT=0; LOW=0; FAILS=0

say() { /system/bin/log -t $TAG "$*"; }
now() { cut -d. -f1 /proc/uptime; }

TOTAL_MB=$(awk '/^MemTotal:/{print int($2/1024)}' /proc/meminfo)
if awk '/^MemTotal:/{t=$2} /^MemAvailable:/{a=$2} END{exit !(a>0 && a<=t)}' /proc/meminfo; then
    MEMKEY=MemAvailable
    [ "${TOTAL_MB:-0}" -ge 1800 ] && MEM_LOW=340 || MEM_LOW=300
else
    MEMKEY=MemFree; MEM_LOW=70
fi
free_mb() { awk -v k="^$MEMKEY:" '$0 ~ k {print int($2/1024)}' /proc/meminfo; }
swap_used_mb() { awk '/^SwapTotal:/{t=$2} /^SwapFree:/{f=$2} END{print int((t-f)/1024)}' /proc/meminfo; }

clean() {
    B=$(free_mb)
    am kill-all >/dev/null 2>&1
    for PKG in com.google.android.gms com.android.systemui; do
        PID=$(pidof "$PKG" 2>/dev/null)
        [ -n "$PID" ] && am send-trim-memory "$PID" COMPLETE >/dev/null 2>&1
    done
    sleep 8
    A=$(free_mb)
    G=$((A - B))
    say "low-ram trim ($1): free $B -> $A MB (+$G)"
    if [ "$G" -lt 40 ]; then
        FAILS=$((FAILS + 1)); [ $FAILS -gt 3 ] && FAILS=3
        MEM_NEXT=$(($(now) + 600 * (1 << FAILS)))
    else
        FAILS=0
        MEM_NEXT=$(($(now) + 600))
    fi
}

OTHERS=""
for P in $(ps -A -o PID,ARGS | awk '$2=="sh" && $3=="'$D'/voiceonly-lowram.sh" {print $1}'); do
    [ "$P" = "$$" ] && continue
    [ "$P" -gt "$$" ] && exit 0
    OTHERS="$OTHERS $P"
done
[ -n "$OTHERS" ] && kill $OTHERS 2>/dev/null
echo $$ > $PIDF
trap '[ "$(cat $PIDF 2>/dev/null)" = "$$" ] && rm -f $PIDF; exit 0' TERM INT HUP EXIT

say "started (pid $$)"
while true; do
    T=$(now)
    if [ "$T" -ge "$MEM_NEXT" ]; then
        if [ "$(free_mb)" -lt "$MEM_LOW" ] && [ "$(swap_used_mb)" -ge 200 ]; then
            LOW=$((LOW + 1))
        else
            LOW=0
        fi
        if [ "$LOW" -ge 2 ]; then
            LOW=0
            clean "low memory"
        fi
    fi
    sleep 15
done
