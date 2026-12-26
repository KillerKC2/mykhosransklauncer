package main

import (
	"encoding/json"
	"fmt"
	"runtime"
	"strings"
)

const (
	mojangManifestURL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
	fabricMetaBase    = "https://meta.fabricmc.net/v2"
	fabricMavenBase   = "https://maven.fabricmc.net/"
)

type versionManifest struct {
	Versions []struct {
		ID   string `json:"id"`
		Type string `json:"type"`
		URL  string `json:"url"`
	} `json:"versions"`
}

type artifact struct {
	Path   string `json:"path"`
	URL    string `json:"url"`
	SHA1   string `json:"sha1"`
	Size   int64  `json:"size"`
	SHASHA string `json:"-"`
}

type library struct {
	Name      string `json:"name"`
	URL       string `json:"url"` // используется в profile Fabric
	SHA1      string `json:"sha1"`
	Size      int64  `json:"size"`
	Downloads struct {
		Artifact    *artifact           `json:"artifact"`
		Classifiers map[string]artifact `json:"classifiers"`
	} `json:"downloads"`
	Natives map[string]string `json:"natives"`
	Rules   []rule            `json:"rules"`
	Extract struct {
		Exclude []string `json:"exclude"`
	} `json:"extract"`
}

type rule struct {
	Action   string `json:"action"`
	OS       struct {
		Name    string `json:"name"`
		Arch    string `json:"arch"`
		Version string `json:"version"`
	} `json:"os"`
	Features map[string]bool `json:"features"`
}

type versionJSON struct {
	ID          string `json:"id"`
	Type        string `json:"type"`
	MainClass   string `json:"mainClass"`
	Assets      string `json:"assets"`
	AssetIndex  struct {
		ID   string `json:"id"`
		URL  string `json:"url"`
		SHA1 string `json:"sha1"`
		Size int64  `json:"size"`
	} `json:"assetIndex"`
	Downloads struct {
		Client artifact `json:"client"`
	} `json:"downloads"`
	Libraries   []library `json:"libraries"`
	JavaVersion struct {
		MajorVersion int `json:"majorVersion"`
	} `json:"javaVersion"`
}

type fabricLoaderEntry struct {
	Loader struct {
		Version string `json:"version"`
		Stable  bool   `json:"stable"`
	} `json:"loader"`
}

type fabricProfile struct {
	ID          string    `json:"id"`
	InheritsFrom string   `json:"inheritsFrom"`
	MainClass   string    `json:"mainClass"`
	Libraries   []library `json:"libraries"`
}

type assetIndex struct {
	Objects map[string]struct {
		Hash string `json:"hash"`
		Size int64  `json:"size"`
	} `json:"objects"`
}

func (l library) mavenPath() string {
	name := l.Name
	ext := "jar"
	if i := strings.Index(name, "@"); i >= 0 {
		ext = name[i+1:]
		name = name[:i]
	}
	parts := strings.Split(name, ":")
	if len(parts) < 3 {
		return ""
	}
	group, artifact, version := parts[0], parts[1], parts[2]
	classifier := ""
	if len(parts) >= 4 {
		classifier = parts[3]
	}
	file := artifact + "-" + version
	if classifier != "" {
		file += "-" + classifier
	}
	return strings.ReplaceAll(group, ".", "/") + "/" + artifact + "/" + version + "/" + file + "." + ext
}

func (l library) downloadURL() string {
	base := l.URL
	if base == "" {
		base = "https://libraries.minecraft.net/"
	}
	return strings.TrimRight(base, "/") + "/" + l.mavenPath()
}

func resolveArtifact(l library) (path, url, sha1 string) {
	if l.Downloads.Artifact != nil && l.Downloads.Artifact.URL != "" {
		return l.Downloads.Artifact.Path, l.Downloads.Artifact.URL, l.Downloads.Artifact.SHA1
	}
	return l.mavenPath(), l.downloadURL(), l.SHA1
}

// rulesAllow — проверка rules для текущей ОС (Windows x64, без features).
func rulesAllow(rules []rule) bool {
	if len(rules) == 0 {
		return true
	}
	allowed := false
	for _, r := range rules {
		if len(r.Features) > 0 {
			// features (demo, custom_resolution, quick_play и т.п.) не запрашиваем — правило не подходит
			continue
		}
		match := true
		if r.OS.Name != "" && r.OS.Name != "windows" {
			match = false
		}
		if r.OS.Arch != "" && r.OS.Arch != "x86_64" && r.OS.Arch != "amd64" && r.OS.Arch != runtime.GOARCH {
			match = false
		}
		if r.OS.Version != "" {
			// конкретные версии Windows не отсеиваем
		}
		if match {
			allowed = r.Action == "allow"
		}
	}
	return allowed
}

func fetchString(url string) (string, error) {
	b, err := httpGetBytes(url)
	if err != nil {
		return "", err
	}
	return string(b), nil
}

func parseJSON(data []byte, v any, what string) error {
	if err := json.Unmarshal(data, v); err != nil {
		return fmt.Errorf("%s: %w", what, err)
	}
	return nil
}
