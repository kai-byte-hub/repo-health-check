package com.zhuyan.chuangyuan.rules;

import com.zhuyan.chuangyuan.model.RepoFile;
import com.zhuyan.chuangyuan.model.RepoSnapshot;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * 测试工具：把临时目录包装成 RepoSnapshot。
 */
public final class TestFixtures {

    private TestFixtures() {
    }

    public static RepoSnapshot fromDir(Path root) {
        List<RepoFile> files = new ArrayList<>();
        try (Stream<Path> s = Files.walk(root)) {
            s.filter(Files::isRegularFile).forEach(p -> {
                String rel = root.relativize(p).toString().replace('\\', '/');
                try {
                    files.add(new RepoFile(rel, Files.size(p)));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        RepoSnapshot snap = new RepoSnapshot();
        snap.setOwner("tester");
        snap.setRepo("demo");
        snap.setRoot(root);
        snap.setFiles(files);
        return snap;
    }

    public static void write(Path root, String rel, String content) {
        Path p = root.resolve(rel);
        try {
            if (p.getParent() != null) {
                Files.createDirectories(p.getParent());
            }
            Files.writeString(p, content);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
