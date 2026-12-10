# Host fingerprint check

`run.sh` runs the TuneURL SDK's own x86_64 native library on a Linux machine. It shows
where the trigger is in an audio file and what `search-fingerprint` returns for it. Use it
to tell a scanner or decoding problem on a device apart from a content or server problem.

```
tools/host-fingerprint/run.sh 01_the_locked_room.mp3
# best trigger positions: 221.5 s, similarity 1.0
# search-fingerprint: 525 CYOA cyon-v2-01_the_locked_room 67%
```

The script patches out Android's symbol versioning, maps bionic's libraries to glibc and
stubs the two bionic-only symbols. It is a test aid only, never shipped.
