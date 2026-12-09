package lib

import java.nio.charset.StandardCharsets.UTF_8

object UploadFileName {
  val MaxLengthBytes = 255

  /**
    * Reduces a client-supplied multipart filename to a safe basename for use in an S3 key.
    * Any directory components (`/` or `\`) are discarded; empty names, `.`, `..`, control characters
    * and names longer than `MaxLengthBytes` bytes are rejected. Spaces are replaced with `_`.
    */
  def sanitise(raw: String): Either[String, String] = {
    val baseName = raw.substring(math.max(raw.lastIndexOf('/'), raw.lastIndexOf('\\')) + 1).replace(' ', '_')

    if (baseName.isEmpty || baseName == "." || baseName == "..") Left("Invalid file name")
    else if (baseName.exists(Character.isISOControl)) Left("Invalid file name")
    else if (baseName.getBytes(UTF_8).length > MaxLengthBytes) Left("File name is too long")
    else Right(baseName)
  }
}
