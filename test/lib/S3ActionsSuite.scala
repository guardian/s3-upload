package lib

import java.net.URI
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import software.amazon.awssdk.services.s3.model.PutObjectRequest

class S3ActionsSuite extends munit.FunSuite {
  private val s3Actions = new S3Actions()

  private def withFile[A](content: String)(run: java.nio.file.Path => A): A = {
    val path = Files.createTempFile("s3-actions-test-", ".tmp")
    try {
      Files.write(path, content.getBytes(UTF_8))
      run(path)
    } finally Files.deleteIfExists(path)
  }

  private def request(key: String) = PutObjectRequest.builder().bucket("test-bucket").key(key).build()

  test("buildSuccess percent-encodes the key for the pretty base URL") {
    val config = new StubConfig(new RecordingS3Client, Some("https://uploads.example.com"))
    val result = S3UploadResponse.buildSuccess(request("2026/12/09/asset[1].txt"), config, "2026/12/09/asset[1].txt")
    assertEquals(result.url, Some(URI.create("https://uploads.example.com/2026/12/09/asset%5B1%5D.txt")))
    assertEquals(result.fileName, Some("2026/12/09/asset[1].txt"))
  }

  test("buildSuccess percent-encodes the key for the raw S3 URL") {
    val config = new StubConfig(new RecordingS3Client)
    val result = S3UploadResponse.buildSuccess(request("2026/12/09/a b#%.txt"), config, "2026/12/09/a b#%.txt")
    assertEquals(result.url, Some(URI.create("https://s3-eu-west-1.amazonaws.com/test-bucket/2026/12/09/a%20b%23%25.txt")))
  }

  test("upload derives the key from the sanitised original name, not the staging path") {
    val client = new RecordingS3Client
    val config = new StubConfig(client)
    val results = Seq("first", "second").map { content =>
      withFile(content)(path => s3Actions.upload(path, "../same name[1].txt", StubS3.user, config, setPublicAcl = false))
    }
    assertEquals(client.puts.map(_.key()).toList, List("2026/12/09/same_name[1].txt", "2026/12/09/same_name[1].txt"))
    assertEquals(client.bodies.toList, List("first", "second"))
    assert(results.forall(_.isInstanceOf[S3UploadSuccess]), results)
  }

  test("upload rejects invalid names without calling S3") {
    val client = new RecordingS3Client
    val result = withFile("x")(path => s3Actions.upload(path, "../..", StubS3.user, new StubConfig(client), setPublicAcl = false))
    assertEquals(result, S3UploadFailure(None, Some("../.."), Some("Invalid file name")))
    assert(client.puts.isEmpty)
  }
}
