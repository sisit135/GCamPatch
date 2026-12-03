# Capture storage and SAF

Static inspection of stock Pixel Camera 10.4.117 (69481630) and 11.1.040 (69703284) found shared MediaStore storage plumbing and multiple recorder sinks. Method names below identify the inspected builds.

| Path | 10.4 | 11.1 | Observed behavior |
| --- | --- | --- | --- |
| Media row and writable descriptor | `rdz.l()`, `rdz.g()` | `vnn.l()`, `vnn.g()` | Inserts a media row and opens a writable descriptor. The 11.1 insertion branches on image and video MIME types. |
| Media transaction | `rdf.close()`, `rdi.close()` | `vmt.close()`, `vmv.close()` | Applies MediaStore batches. Close paths can update or delete rows, so a return from close alone does not establish a successful save. |
| Video sinks | `rnq.a()`, `qlb.a()`, `qmj.u()/v()` | `vxv.a()`, `utq.a()`, `uvp.u()/v()` | Uses MediaMuxer file descriptors and MediaRecorder descriptor or path overloads. Temporary path-based muxers also exist. |
| Pending-video recovery | `kjv.run()` | `oev.run()` | Reopens an existing video for inspection and can clear `IS_PENDING`. This path also runs for recovery. |

The 11.1 APK also has EXIF rewrite paths, so a still can change after the first byte stream closes. RAW+JPEG and compound media need stable grouping and finalization before export.

## Custom MediaStore folder

A user-defined folder such as `DCIM/My Captures/` can stay on the stock MediaStore volume. Android accepts `RELATIVE_PATH` under a top-level directory allowed for the media type. Keep the original collection, MIME type, file name and publication state so the save still returns a MediaStore URI. A different volume needs separate handling and an arbitrary SAF tree uses a different provider. [Android MediaStore relative path](https://developer.android.com/reference/android/provider/MediaStore.MediaColumns#RELATIVE_PATH)

The earliest matching location is Camera's output destination model:

| Camera build | Destination factories | Consumers |
| --- | --- | --- |
| `69481630` | `rdw.a(...)` | `rdj.a(...)` constructs MediaStore insertion values. `rdw.b(...)` constructs the corresponding filesystem path. |
| `69703284` | `vnk.a(...)` | `vmw.a(...)` constructs MediaStore insertion values. `vnk.b(...)` constructs the corresponding filesystem path. The transaction in `vmt.close()` also derives metadata from a filesystem path. |

Both factories contain the validation string `Cannot publish %s to %s`. On 11.1 the destination's subfolder feeds both the `%s/%s` value passed to MediaStore and the `File` path used by Camera. A runtime matcher can corroborate the factory with those two consumers, then change the subfolder once at destination creation. This keeps the metadata and file path in agreement through descriptor opens and batched publication.

The initial scope is new image and video destinations under Camera's stock public capture folder on the existing volume. Keep app-private staging and caller-supplied output URIs on their original paths. Validate the folder in the module before enabling redirection. Device tests should cover JPEG, RAW+JPEG, video, the review thumbnail, and recovery after interruption.

## SAF integration

A post-save copy fits the observed lifecycle. Wait for a successful, finalized MediaStore item and read its URI. In the module process, use a folder selected with `ACTION_OPEN_DOCUMENT_TREE` and persist the grant. Create an output document with the original MIME type and stream the finalized bytes. The Camera process and module have distinct UIDs. An automatic exporter needs an explicit source read grant from Camera or a user-granted read path. Verify that handoff before hooking a save callback. Keep the original if export fails and deduplicate by the source MediaStore URI. [Android SAF guide](https://developer.android.com/training/data-storage/shared/documents-files)

A direct SAF sink requires replacing MediaStore-specific publication and bookkeeping, including the URI used for review. The stock video paths also need a descriptor compatible with the muxer and provider. Android permits some provider modes to return a pipe, so a writable URI alone gives insufficient evidence that a provider can support direct recording. [Android ContentResolver](https://developer.android.com/reference/android/content/ContentResolver#openFileDescriptor(android.net.Uri,java.lang.String)) · [Android MediaMuxer](https://developer.android.com/reference/android/media/MediaMuxer)
