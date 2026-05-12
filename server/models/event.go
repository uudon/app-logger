package models

import "time"

// Event represents a single application event log
type Event struct {
	EventID          string    `json:"eventId"`
	AppID            string    `json:"appId"`
	Platform         string    `json:"platform"`
	AppVersion       string    `json:"appVersion"`
	EventType        string    `json:"eventType"`
	EventName        string    `json:"eventName"`
	UserPhoneHash    string    `json:"userPhoneHash"`
	BizPhoneHash     string    `json:"bizPhoneHash"`
	UserPhoneMasked  string    `json:"userPhoneMasked"`
	BizPhoneMasked   string    `json:"bizPhoneMasked"`
	SessionID        string    `json:"sessionId"`
	TraceID          string    `json:"traceId"`
	PageName         string    `json:"pageName"`
	ElementName      string    `json:"elementName"`
	ApiURL           string    `json:"apiUrl"`
	ApiMethod        string    `json:"apiMethod"`
	HttpCode         int32     `json:"httpCode"`
	BusinessCode     string    `json:"businessCode"`
	CostTimeMs       int64     `json:"costTimeMs"`
	RequestBody      string    `json:"requestBody"`
	ResponseBody     string    `json:"responseBody"`
	ErrorMessage     string    `json:"errorMessage"`
	StackTrace       string    `json:"stackTrace"`
	DeviceModel      string    `json:"deviceModel"`
	OsVersion        string    `json:"osVersion"`
	NetworkType      string    `json:"networkType"`
	CreatedAt        time.Time `json:"createdAt"`
}

// BatchRequest represents a batch of events to insert
type BatchRequest struct {
	AppID    string  `json:"appId"`
	Platform string  `json:"platform"`
	Events   []Event `json:"events"`
}

// BatchResponse represents the response after inserting a batch
type BatchResponse struct {
	Received int `json:"received"`
	Inserted int `json:"inserted"`
}

// SearchRequest represents search criteria for querying logs
type SearchRequest struct {
	UserPhoneHash *string     `json:"userPhoneHash,omitempty"`
	BizPhoneHash  *string     `json:"bizPhoneHash,omitempty"`
	TraceID       *string     `json:"traceId,omitempty"`
	EventType     *string     `json:"eventType,omitempty"`
	StartTime     *time.Time  `json:"startTime,omitempty"`
	EndTime       *time.Time  `json:"endTime,omitempty"`
	Limit         int         `json:"limit"`
}

// SearchResponse represents the result of a search query
type SearchResponse struct {
	Total int     `json:"total"`
	Logs  []Event `json:"logs"`
}
