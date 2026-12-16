package controllers

import java.nio.file.Files
import lib.{RecordingS3Client, S3Actions, S3UploadSuccess, StubConfig, StubS3}
import play.api.libs.Files.SingletonTemporaryFileCreator
import play.api.mvc.MultipartFormData.FilePart

class ApplicationSuite extends munit.FunSuite {
  private def part(filename: String, content: String) = {
    val ref = SingletonTemporaryFileCreator.create("multipart", "upload")
    Files.write(ref.path, content.getBytes)
    FilePart("file", filename, None, ref)
  }

  test("uploads every part from its own temporary file and deletes them all") {
    val client = new RecordingS3Client
    val parts = Seq(part("same.txt", "one"), part("same.txt", "two"), part("../escape.txt", "three"))
    val results = Application.uploadParts(new S3Actions(), parts, StubS3.user, new StubConfig(client), setPublicAcl = false)

    assert(results.forall(_.isInstanceOf[S3UploadSuccess]), results)
    assertEquals(client.bodies.toList, List("one", "two", "three"))
    assertEquals(client.puts.last.key(), "2026/12/09/escape.txt")
    parts.foreach(p => assert(!Files.exists(p.ref.path), p.ref.path))
  }

  test("deletes temporary files when the S3 upload throws") {
    val client = new RecordingS3Client(_ => throw new RuntimeException("boom"))
    val parts = Seq(part("asset[1].txt", "one"), part("other.txt", "two"))
    intercept[RuntimeException] {
      Application.uploadParts(new S3Actions(), parts, StubS3.user, new StubConfig(client), setPublicAcl = false)
    }
    parts.foreach(p => assert(!Files.exists(p.ref.path), p.ref.path))
  }
}
